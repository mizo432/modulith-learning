package undecided.agiloom.productDiscovery.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.productDiscovery.internal.HypothesisRepository;
import undecided.agiloom.productDiscovery.internal.IssueRepository;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.agiloom.productDiscovery.spi.HypothesisCreated;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("CreateHypothesisCommandServiceのテスト")
class CreateHypothesisCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 8, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private HypothesisRepository hypothesisRepository;
  @Mock private IssueRepository issueRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private CreateHypothesisCommandService service;
  private SnowflakeId hypothesisId;
  private SnowflakeId issueId;

  @BeforeEach
  void setUp() {
    hypothesisId = SnowflakeId.of(845L);
    issueId = SnowflakeId.of(842L);
    service =
        new CreateHypothesisCommandService(
            hypothesisRepository, issueRepository, snowflakeIdGenerator, eventPublisher, FIXED_CLOCK);
  }

  private CreateHypothesisCommand.CreateHypothesisCommandBuilder validCommand() {
    return CreateHypothesisCommand.builder()
        .issueId(issueId)
        .title("見積もり前に要求を分割すれば手戻りが減る")
        .verificationMethod("2スプリント分の手戻り件数を比較する");
  }

  private CreateHypothesisCommand fullCommand() {
    return validCommand().hypothesisContent("要求をINVEST基準で分割してから見積もる").build();
  }

  private void stubSave() {
    when(issueRepository.existsById(issueId)).thenReturn(true);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(hypothesisId);
    when(hypothesisRepository.save(any(Hypothesis.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private Hypothesis capturedSaved() {
    ArgumentCaptor<Hypothesis> captor = ArgumentCaptor.forClass(Hypothesis.class);
    verify(hypothesisRepository).save(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("仮説を作成したとき、全項目が保存され状態が未検証となりIDが返る")
  void shouldSaveHypothesisWithAllFields() {
    stubSave();

    SnowflakeId result = service.execute(fullCommand());

    assertThat(result).isEqualTo(hypothesisId);
    Hypothesis saved = capturedSaved();
    assertThat(saved.getId()).isEqualTo(hypothesisId);
    assertThat(saved.getIssueId()).isEqualTo(issueId);
    assertThat(saved.getTitle()).isEqualTo("見積もり前に要求を分割すれば手戻りが減る");
    assertThat(saved.getHypothesisContent()).isEqualTo("要求をINVEST基準で分割してから見積もる");
    assertThat(saved.getVerificationMethod()).isEqualTo("2スプリント分の手戻り件数を比較する");
    assertThat(saved.getStatus()).isEqualTo(HypothesisStatus.UNVERIFIED);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("仮説内容を省略したとき、仮説内容はnullで保存される")
  void shouldSaveHypothesisWithoutContent() {
    stubSave();

    service.execute(validCommand().build());

    assertThat(capturedSaved().getHypothesisContent()).isNull();
  }

  @Test
  @DisplayName("仮説内容が空白のとき、nullとして保存される")
  void shouldSaveBlankContentAsNull() {
    stubSave();

    service.execute(validCommand().hypothesisContent("  ").build());

    assertThat(capturedSaved().getHypothesisContent()).isNull();
  }

  @Test
  @DisplayName("仮説を作成したとき、HypothesisCreatedイベントが発行される")
  void shouldPublishHypothesisCreatedEvent() {
    stubSave();

    service.execute(fullCommand());

    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue())
        .isInstanceOfSatisfying(
            HypothesisCreated.class,
            event -> {
              assertThat(event.hypothesisId()).isEqualTo(hypothesisId);
              assertThat(event.issueId()).isEqualTo(issueId);
              assertThat(event.title()).isEqualTo("見積もり前に要求を分割すれば手戻りが減る");
              assertThat(event.hypothesisContent()).isEqualTo("要求をINVEST基準で分割してから見積もる");
              assertThat(event.verificationMethod()).isEqualTo("2スプリント分の手戻り件数を比較する");
              assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
            });
  }

  @Test
  @DisplayName("関連課題が存在しないとき、EntityNotFoundExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenIssueNotFound() {
    when(issueRepository.existsById(issueId)).thenReturn(false);
    CreateHypothesisCommand command = fullCommand();

    assertThatThrownBy(() -> service.execute(command)).isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(hypothesisRepository, eventPublisher);
  }

  @Test
  @DisplayName("関連課題IDがnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenIssueIdIsNull() {
    // Lombok の @NonNull により builder では null を渡せないため、引数なしコンストラクタで組み立てる
    CreateHypothesisCommand command = new CreateHypothesisCommand();
    command.setTitle("仮説");
    command.setVerificationMethod("検証方法");

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(issueRepository, hypothesisRepository, eventPublisher);
  }

  @Test
  @DisplayName("仮説名が空のとき、IllegalArgumentExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenTitleIsEmpty() {
    CreateHypothesisCommand command = validCommand().title("").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(hypothesisRepository, eventPublisher);
  }

  @Test
  @DisplayName("仮説名がnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTitleIsNull() {
    CreateHypothesisCommand command = new CreateHypothesisCommand();
    command.setIssueId(issueId);
    command.setVerificationMethod("検証方法");

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("検証方法が空白のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenVerificationMethodIsBlank() {
    CreateHypothesisCommand command = validCommand().verificationMethod(" ").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(hypothesisRepository, eventPublisher);
  }

  @Test
  @DisplayName("検証方法がnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenVerificationMethodIsNull() {
    CreateHypothesisCommand command = new CreateHypothesisCommand();
    command.setIssueId(issueId);
    command.setTitle("仮説");

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("仮説名がちょうど200文字のとき、作成できる")
  void shouldAcceptTitleAtMaxLength() {
    stubSave();

    service.execute(validCommand().title("あ".repeat(Hypothesis.TITLE_MAX_LENGTH)).build());

    assertThat(capturedSaved().getTitle()).hasSize(200);
  }

  @Test
  @DisplayName("仮説名が200文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTitleTooLong() {
    CreateHypothesisCommand command =
        validCommand().title("あ".repeat(Hypothesis.TITLE_MAX_LENGTH + 1)).build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("検証方法がちょうど200文字のとき、作成できる")
  void shouldAcceptVerificationMethodAtMaxLength() {
    stubSave();

    service.execute(
        validCommand()
            .verificationMethod("あ".repeat(Hypothesis.VERIFICATION_METHOD_MAX_LENGTH))
            .build());

    assertThat(capturedSaved().getVerificationMethod()).hasSize(200);
  }

  @Test
  @DisplayName("検証方法が200文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenVerificationMethodTooLong() {
    CreateHypothesisCommand command =
        validCommand()
            .verificationMethod("あ".repeat(Hypothesis.VERIFICATION_METHOD_MAX_LENGTH + 1))
            .build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
