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
import undecided.agiloom.productDiscovery.internal.IssueRepository;
import undecided.agiloom.productDiscovery.internal.RequestRepository;
import undecided.agiloom.productDiscovery.spi.Request;
import undecided.agiloom.productDiscovery.spi.RequestRegistered;
import undecided.agiloom.productDiscovery.spi.RequestStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("RegisterRequestCommandServiceのテスト")
class RegisterRequestCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 8, 12, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private RequestRepository requestRepository;
  @Mock private IssueRepository issueRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RegisterRequestCommandService service;
  private SnowflakeId requestId;
  private SnowflakeId issueId;

  @BeforeEach
  void setUp() {
    requestId = SnowflakeId.of(848L);
    issueId = SnowflakeId.of(842L);
    service =
        new RegisterRequestCommandService(
            requestRepository, issueRepository, snowflakeIdGenerator, eventPublisher, FIXED_CLOCK);
  }

  private RegisterRequestCommand.RegisterRequestCommandBuilder validCommand() {
    return RegisterRequestCommand.builder()
        .issueId(issueId)
        .title("バックログをCSVで出力したい")
        .content("週次報告のためにプロダクトバックログを表計算ソフトで加工したい");
  }

  private RegisterRequestCommand fullCommand() {
    return validCommand().submitter("山田太郎").build();
  }

  private void stubSave() {
    when(issueRepository.existsById(issueId)).thenReturn(true);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(requestId);
    when(requestRepository.save(any(Request.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private Request capturedSaved() {
    ArgumentCaptor<Request> captor = ArgumentCaptor.forClass(Request.class);
    verify(requestRepository).save(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("要望を登録したとき、全項目が保存され状態が新規となりIDが返る")
  void shouldSaveRequestWithAllFields() {
    stubSave();

    SnowflakeId result = service.execute(fullCommand());

    assertThat(result).isEqualTo(requestId);
    Request saved = capturedSaved();
    assertThat(saved.getId()).isEqualTo(requestId);
    assertThat(saved.getIssueId()).isEqualTo(issueId);
    assertThat(saved.getTitle()).isEqualTo("バックログをCSVで出力したい");
    assertThat(saved.getContent()).isEqualTo("週次報告のためにプロダクトバックログを表計算ソフトで加工したい");
    assertThat(saved.getSubmitter()).isEqualTo("山田太郎");
    assertThat(saved.getStatus()).isEqualTo(RequestStatus.NEW);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("提出者を省略したとき、提出者はnullで保存される")
  void shouldSaveRequestWithoutSubmitter() {
    stubSave();

    service.execute(validCommand().build());

    assertThat(capturedSaved().getSubmitter()).isNull();
  }

  @Test
  @DisplayName("提出者が空白のとき、nullとして保存される")
  void shouldSaveBlankSubmitterAsNull() {
    stubSave();

    service.execute(validCommand().submitter("  ").build());

    assertThat(capturedSaved().getSubmitter()).isNull();
  }

  @Test
  @DisplayName("要望を登録したとき、RequestRegisteredイベントが発行される")
  void shouldPublishRequestRegisteredEvent() {
    stubSave();

    service.execute(fullCommand());

    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue())
        .isInstanceOfSatisfying(
            RequestRegistered.class,
            event -> {
              assertThat(event.requestId()).isEqualTo(requestId);
              assertThat(event.issueId()).isEqualTo(issueId);
              assertThat(event.title()).isEqualTo("バックログをCSVで出力したい");
              assertThat(event.content())
                  .isEqualTo("週次報告のためにプロダクトバックログを表計算ソフトで加工したい");
              assertThat(event.submitter()).isEqualTo("山田太郎");
              assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
            });
  }

  @Test
  @DisplayName("関連課題が存在しないとき、EntityNotFoundExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenIssueNotFound() {
    when(issueRepository.existsById(issueId)).thenReturn(false);
    RegisterRequestCommand command = fullCommand();

    assertThatThrownBy(() -> service.execute(command)).isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(requestRepository, eventPublisher);
  }

  @Test
  @DisplayName("関連課題IDがnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenIssueIdIsNull() {
    // Lombok の @NonNull により builder では null を渡せないため、引数なしコンストラクタで組み立てる
    RegisterRequestCommand command = new RegisterRequestCommand();
    command.setTitle("要望");
    command.setContent("詳細");

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(issueRepository, requestRepository, eventPublisher);
  }

  @Test
  @DisplayName("要望名が空のとき、IllegalArgumentExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenTitleIsEmpty() {
    RegisterRequestCommand command = validCommand().title("").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(requestRepository, eventPublisher);
  }

  @Test
  @DisplayName("要望名がnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTitleIsNull() {
    RegisterRequestCommand command = new RegisterRequestCommand();
    command.setIssueId(issueId);
    command.setContent("詳細");

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("詳細が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenContentIsBlank() {
    RegisterRequestCommand command = validCommand().content(" ").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(requestRepository, eventPublisher);
  }

  @Test
  @DisplayName("詳細がnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenContentIsNull() {
    RegisterRequestCommand command = new RegisterRequestCommand();
    command.setIssueId(issueId);
    command.setTitle("要望");

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("要望名がちょうど200文字のとき、登録できる")
  void shouldAcceptTitleAtMaxLength() {
    stubSave();

    service.execute(validCommand().title("あ".repeat(Request.TITLE_MAX_LENGTH)).build());

    assertThat(capturedSaved().getTitle()).hasSize(200);
  }

  @Test
  @DisplayName("要望名が200文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTitleTooLong() {
    RegisterRequestCommand command =
        validCommand().title("あ".repeat(Request.TITLE_MAX_LENGTH + 1)).build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("詳細がちょうど2000文字のとき、登録できる")
  void shouldAcceptContentAtMaxLength() {
    stubSave();

    service.execute(validCommand().content("あ".repeat(Request.CONTENT_MAX_LENGTH)).build());

    assertThat(capturedSaved().getContent()).hasSize(2000);
  }

  @Test
  @DisplayName("詳細が2000文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenContentTooLong() {
    RegisterRequestCommand command =
        validCommand().content("あ".repeat(Request.CONTENT_MAX_LENGTH + 1)).build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("提出者がちょうど100文字のとき、登録できる")
  void shouldAcceptSubmitterAtMaxLength() {
    stubSave();

    service.execute(validCommand().submitter("あ".repeat(Request.SUBMITTER_MAX_LENGTH)).build());

    assertThat(capturedSaved().getSubmitter()).hasSize(100);
  }

  @Test
  @DisplayName("提出者が100文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenSubmitterTooLong() {
    RegisterRequestCommand command =
        validCommand().submitter("あ".repeat(Request.SUBMITTER_MAX_LENGTH + 1)).build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
