package undecided.agiloom.productDiscovery.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.productDiscovery.internal.HypothesisRepository;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;
import undecided.agiloom.productDiscovery.spi.HypothesisUpdated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("UpdateHypothesisCommandServiceのテスト")
class UpdateHypothesisCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 8, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private HypothesisRepository hypothesisRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateHypothesisCommandService service;
  private SnowflakeId hypothesisId;
  private SnowflakeId issueId;

  @BeforeEach
  void setUp() {
    hypothesisId = SnowflakeId.of(846L);
    issueId = SnowflakeId.of(842L);
    service = new UpdateHypothesisCommandService(hypothesisRepository, eventPublisher, FIXED_CLOCK);
  }

  private Hypothesis existing(HypothesisStatus status) {
    return Hypothesis.builder()
        .id(hypothesisId)
        .issueId(issueId)
        .title("旧仮説名")
        .hypothesisContent("旧仮説内容")
        .verificationMethod("旧検証方法")
        .status(status)
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .build();
  }

  private UpdateHypothesisCommand.UpdateHypothesisCommandBuilder validCommand() {
    return UpdateHypothesisCommand.builder()
        .hypothesisId(hypothesisId)
        .title("見積もり前に要求を分割すれば手戻りが減る")
        .hypothesisContent("要求をINVEST基準で分割してから見積もる")
        .verificationMethod("2スプリント分の手戻り件数を比較する")
        .status(HypothesisStatus.VERIFYING);
  }

  private void stubFound(HypothesisStatus status) {
    when(hypothesisRepository.findById(hypothesisId)).thenReturn(Optional.of(existing(status)));
  }

  private void stubFoundAndSave(HypothesisStatus status) {
    stubFound(status);
    when(hypothesisRepository.save(any(Hypothesis.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private Hypothesis capturedSaved() {
    ArgumentCaptor<Hypothesis> captor = ArgumentCaptor.forClass(Hypothesis.class);
    verify(hypothesisRepository).save(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("仮説を更新したとき、全項目と状態と更新日時が更新され、関連課題と作成日時は変わらない")
  void shouldUpdateAllFields() {
    stubFoundAndSave(HypothesisStatus.UNVERIFIED);

    SnowflakeId result = service.execute(validCommand().build());

    assertThat(result).isEqualTo(hypothesisId);
    Hypothesis saved = capturedSaved();
    assertThat(saved.getTitle()).isEqualTo("見積もり前に要求を分割すれば手戻りが減る");
    assertThat(saved.getHypothesisContent()).isEqualTo("要求をINVEST基準で分割してから見積もる");
    assertThat(saved.getVerificationMethod()).isEqualTo("2スプリント分の手戻り件数を比較する");
    assertThat(saved.getStatus()).isEqualTo(HypothesisStatus.VERIFYING);
    assertThat(saved.getIssueId()).isEqualTo(issueId);
    assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("仮説を更新したとき、HypothesisUpdatedイベントが更新後の内容で発行される")
  void shouldPublishHypothesisUpdated() {
    stubFoundAndSave(HypothesisStatus.VERIFYING);

    service.execute(validCommand().status(HypothesisStatus.SUPPORTED).build());

    ArgumentCaptor<HypothesisUpdated> captor = ArgumentCaptor.forClass(HypothesisUpdated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    HypothesisUpdated event = captor.getValue();
    assertThat(event.hypothesisId()).isEqualTo(hypothesisId);
    assertThat(event.issueId()).isEqualTo(issueId);
    assertThat(event.title()).isEqualTo("見積もり前に要求を分割すれば手戻りが減る");
    assertThat(event.hypothesisContent()).isEqualTo("要求をINVEST基準で分割してから見積もる");
    assertThat(event.verificationMethod()).isEqualTo("2スプリント分の手戻り件数を比較する");
    assertThat(event.status()).isEqualTo(HypothesisStatus.SUPPORTED);
    assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
  }

  @ParameterizedTest(name = "{0} → {1}")
  @CsvSource({
    "UNVERIFIED, UNVERIFIED",
    "UNVERIFIED, VERIFYING",
    "VERIFYING, VERIFYING",
    "VERIFYING, SUPPORTED",
    "VERIFYING, REFUTED"
  })
  @DisplayName("ステートマシン図にある遷移（同じ状態のままを含む）は更新できる")
  void shouldAllowTransition(HypothesisStatus from, HypothesisStatus to) {
    stubFoundAndSave(from);

    service.execute(validCommand().status(to).build());

    assertThat(capturedSaved().getStatus()).isEqualTo(to);
  }

  @ParameterizedTest(name = "{0} → {1}")
  @CsvSource({"UNVERIFIED, SUPPORTED", "UNVERIFIED, REFUTED", "VERIFYING, UNVERIFIED"})
  @DisplayName("ステートマシン図に無い遷移はIllegalStateExceptionとなり保存・発行されない")
  void shouldRejectInvalidTransition(HypothesisStatus from, HypothesisStatus to) {
    stubFound(from);

    assertThatThrownBy(() -> service.execute(validCommand().status(to).build()))
        .isInstanceOf(IllegalStateException.class);
    verify(hypothesisRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @ParameterizedTest(name = "{0}")
  @CsvSource({"SUPPORTED", "REFUTED"})
  @DisplayName("終端状態（支持・反証）の仮説は同じ状態でも更新できない")
  void shouldRejectUpdateInTerminalStatus(HypothesisStatus terminal) {
    stubFound(terminal);

    assertThatThrownBy(() -> service.execute(validCommand().status(terminal).build()))
        .isInstanceOf(IllegalStateException.class);
    verify(hypothesisRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("仮説内容が空白のとき、nullとして保存される")
  void shouldSaveBlankContentAsNull() {
    stubFoundAndSave(HypothesisStatus.UNVERIFIED);

    service.execute(validCommand().hypothesisContent("  ").build());

    assertThat(capturedSaved().getHypothesisContent()).isNull();
  }

  @Test
  @DisplayName("仮説名が200文字のとき、更新できる")
  void shouldAcceptTitleAtMaxLength() {
    stubFoundAndSave(HypothesisStatus.UNVERIFIED);

    service.execute(validCommand().title("あ".repeat(Hypothesis.TITLE_MAX_LENGTH)).build());

    assertThat(capturedSaved().getTitle()).hasSize(Hypothesis.TITLE_MAX_LENGTH);
  }

  @Test
  @DisplayName("仮説名が201文字のとき、IllegalArgumentExceptionとなる")
  void shouldRejectTitleOverMaxLength() {
    assertThatThrownBy(
            () ->
                service.execute(
                    validCommand().title("あ".repeat(Hypothesis.TITLE_MAX_LENGTH + 1)).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(hypothesisRepository, eventPublisher);
  }

  @Test
  @DisplayName("検証方法が200文字のとき、更新できる")
  void shouldAcceptVerificationMethodAtMaxLength() {
    stubFoundAndSave(HypothesisStatus.UNVERIFIED);

    service.execute(
        validCommand()
            .verificationMethod("あ".repeat(Hypothesis.VERIFICATION_METHOD_MAX_LENGTH))
            .build());

    assertThat(capturedSaved().getVerificationMethod())
        .hasSize(Hypothesis.VERIFICATION_METHOD_MAX_LENGTH);
  }

  @Test
  @DisplayName("検証方法が201文字のとき、IllegalArgumentExceptionとなる")
  void shouldRejectVerificationMethodOverMaxLength() {
    assertThatThrownBy(
            () ->
                service.execute(
                    validCommand()
                        .verificationMethod(
                            "あ".repeat(Hypothesis.VERIFICATION_METHOD_MAX_LENGTH + 1))
                        .build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(hypothesisRepository, eventPublisher);
  }

  @Test
  @DisplayName("仮説名が空のとき、IllegalArgumentExceptionとなる")
  void shouldRejectEmptyTitle() {
    assertThatThrownBy(() -> service.execute(validCommand().title("").build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(hypothesisRepository, eventPublisher);
  }

  @Test
  @DisplayName("検証方法が空白のみのとき、IllegalArgumentExceptionとなる")
  void shouldRejectBlankVerificationMethod() {
    assertThatThrownBy(() -> service.execute(validCommand().verificationMethod("  ").build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(hypothesisRepository, eventPublisher);
  }

  @Test
  @DisplayName("状態が未指定のとき、IllegalArgumentExceptionとなる")
  void shouldRejectNullStatus() {
    assertThatThrownBy(() -> service.execute(validCommand().status(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(hypothesisRepository, eventPublisher);
  }

  @Test
  @DisplayName("存在しない仮説を更新しようとしたとき、EntityNotFoundExceptionとなる")
  void shouldThrowWhenHypothesisNotFound() {
    when(hypothesisRepository.findById(hypothesisId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(eventPublisher);
  }
}
