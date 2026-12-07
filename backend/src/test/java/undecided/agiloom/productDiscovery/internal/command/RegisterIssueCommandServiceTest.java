package undecided.agiloom.productDiscovery.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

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
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.agiloom.productDiscovery.spi.IssueRegistered;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("RegisterIssueCommandServiceのテスト")
class RegisterIssueCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 7, 21, 30);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private IssueRepository issueRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RegisterIssueCommandService service;
  private SnowflakeId issueId;

  @BeforeEach
  void setUp() {
    issueId = SnowflakeId.of(842L);
    service =
        new RegisterIssueCommandService(
            issueRepository, snowflakeIdGenerator, eventPublisher, FIXED_CLOCK);
  }

  private RegisterIssueCommand fullCommand() {
    return RegisterIssueCommand.builder()
        .title("見積もりの手戻りが多い")
        .background("要求の粒度がチームごとに異なる")
        .impact("スプリント計画が毎回やり直しになる")
        .reporter("山田 花子")
        .build();
  }

  private void stubSave() {
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(issueId);
    when(issueRepository.save(any(Issue.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private Issue capturedSaved() {
    ArgumentCaptor<Issue> captor = ArgumentCaptor.forClass(Issue.class);
    verify(issueRepository).save(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("課題を登録したとき、全項目が保存され状態が新規となりIDが返る")
  void shouldSaveIssueWithAllFields() {
    stubSave();

    SnowflakeId result = service.execute(fullCommand());

    assertThat(result).isEqualTo(issueId);
    Issue saved = capturedSaved();
    assertThat(saved.getId()).isEqualTo(issueId);
    assertThat(saved.getTitle()).isEqualTo("見積もりの手戻りが多い");
    assertThat(saved.getBackground()).isEqualTo("要求の粒度がチームごとに異なる");
    assertThat(saved.getImpact()).isEqualTo("スプリント計画が毎回やり直しになる");
    assertThat(saved.getReporter()).isEqualTo("山田 花子");
    assertThat(saved.getStatus()).isEqualTo(IssueStatus.NEW);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("任意項目を省略したとき、課題名だけで登録でき任意項目はnullとなる")
  void shouldSaveIssueWithTitleOnly() {
    stubSave();

    service.execute(RegisterIssueCommand.builder().title("課題名のみ").build());

    Issue saved = capturedSaved();
    assertThat(saved.getTitle()).isEqualTo("課題名のみ");
    assertThat(saved.getBackground()).isNull();
    assertThat(saved.getImpact()).isNull();
    assertThat(saved.getReporter()).isNull();
    assertThat(saved.getStatus()).isEqualTo(IssueStatus.NEW);
  }

  @Test
  @DisplayName("任意項目が空白のとき、nullとして保存される")
  void shouldSaveBlankOptionalFieldsAsNull() {
    stubSave();

    service.execute(
        RegisterIssueCommand.builder().title("課題").background("").impact("  ").reporter(" ").build());

    Issue saved = capturedSaved();
    assertThat(saved.getBackground()).isNull();
    assertThat(saved.getImpact()).isNull();
    assertThat(saved.getReporter()).isNull();
  }

  @Test
  @DisplayName("課題を登録したとき、IssueRegisteredイベントが発行される")
  void shouldPublishIssueRegisteredEvent() {
    stubSave();

    service.execute(fullCommand());

    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue())
        .isInstanceOfSatisfying(
            IssueRegistered.class,
            event -> {
              assertThat(event.issueId()).isEqualTo(issueId);
              assertThat(event.title()).isEqualTo("見積もりの手戻りが多い");
              assertThat(event.background()).isEqualTo("要求の粒度がチームごとに異なる");
              assertThat(event.impact()).isEqualTo("スプリント計画が毎回やり直しになる");
              assertThat(event.reporter()).isEqualTo("山田 花子");
              assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
            });
  }

  @Test
  @DisplayName("課題名が空のとき、IllegalArgumentExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenTitleIsEmpty() {
    RegisterIssueCommand command = RegisterIssueCommand.builder().title("").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(issueRepository, eventPublisher);
  }

  @Test
  @DisplayName("課題名がnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTitleIsNull() {
    RegisterIssueCommand command = new RegisterIssueCommand();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("課題名がちょうど200文字のとき、登録できる")
  void shouldAcceptTitleAtMaxLength() {
    stubSave();

    service.execute(
        RegisterIssueCommand.builder().title("あ".repeat(Issue.TITLE_MAX_LENGTH)).build());

    assertThat(capturedSaved().getTitle()).hasSize(200);
  }

  @Test
  @DisplayName("課題名が200文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTitleTooLong() {
    RegisterIssueCommand command =
        RegisterIssueCommand.builder().title("あ".repeat(Issue.TITLE_MAX_LENGTH + 1)).build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("報告者がちょうど100文字のとき、登録できる")
  void shouldAcceptReporterAtMaxLength() {
    stubSave();

    service.execute(
        RegisterIssueCommand.builder()
            .title("課題")
            .reporter("あ".repeat(Issue.REPORTER_MAX_LENGTH))
            .build());

    assertThat(capturedSaved().getReporter()).hasSize(100);
  }

  @Test
  @DisplayName("報告者が100文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenReporterTooLong() {
    RegisterIssueCommand command =
        RegisterIssueCommand.builder()
            .title("課題")
            .reporter("あ".repeat(Issue.REPORTER_MAX_LENGTH + 1))
            .build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
