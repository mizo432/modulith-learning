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
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.productDiscovery.internal.IssueRepository;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.agiloom.productDiscovery.spi.IssueUpdated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("UpdateIssueCommandServiceのテスト")
class UpdateIssueCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 7, 21, 30);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 8, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private IssueRepository issueRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateIssueCommandService service;
  private SnowflakeId issueId;

  @BeforeEach
  void setUp() {
    issueId = SnowflakeId.of(843L);
    service = new UpdateIssueCommandService(issueRepository, eventPublisher, FIXED_CLOCK);
  }

  private Issue existingIssue(IssueStatus status) {
    return Issue.builder()
        .id(issueId)
        .title("旧課題名")
        .background("旧背景")
        .impact("旧影響")
        .reporter("山田 花子")
        .status(status)
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .build();
  }

  private UpdateIssueCommand.UpdateIssueCommandBuilder baseCommand() {
    return UpdateIssueCommand.builder()
        .issueId(issueId)
        .title("新課題名")
        .background("新背景")
        .impact("新影響")
        .status(IssueStatus.INVESTIGATING);
  }

  private void stubFound(IssueStatus status) {
    when(issueRepository.findById(issueId)).thenReturn(Optional.of(existingIssue(status)));
  }

  private void stubSave() {
    when(issueRepository.save(any(Issue.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private Issue captureSaved() {
    ArgumentCaptor<Issue> captor = ArgumentCaptor.forClass(Issue.class);
    verify(issueRepository).save(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("課題を更新したとき、課題名・背景・影響・状態と更新日時が更新され、報告者と作成日時は変わらない")
  void shouldUpdateFields() {
    stubFound(IssueStatus.NEW);
    stubSave();

    SnowflakeId result = service.execute(baseCommand().build());

    assertThat(result).isEqualTo(issueId);
    Issue saved = captureSaved();
    assertThat(saved.getId()).isEqualTo(issueId);
    assertThat(saved.getTitle()).isEqualTo("新課題名");
    assertThat(saved.getBackground()).isEqualTo("新背景");
    assertThat(saved.getImpact()).isEqualTo("新影響");
    assertThat(saved.getStatus()).isEqualTo(IssueStatus.INVESTIGATING);
    assertThat(saved.getReporter()).isEqualTo("山田 花子");
    assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("課題を更新したとき、IssueUpdatedイベントが発行される")
  void shouldPublishIssueUpdatedEvent() {
    stubFound(IssueStatus.NEW);
    stubSave();

    service.execute(baseCommand().build());

    ArgumentCaptor<IssueUpdated> captor = ArgumentCaptor.forClass(IssueUpdated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    IssueUpdated event = captor.getValue();
    assertThat(event.issueId()).isEqualTo(issueId);
    assertThat(event.title()).isEqualTo("新課題名");
    assertThat(event.background()).isEqualTo("新背景");
    assertThat(event.impact()).isEqualTo("新影響");
    assertThat(event.reporter()).isEqualTo("山田 花子");
    assertThat(event.status()).isEqualTo(IssueStatus.INVESTIGATING);
    assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
  }

  @ParameterizedTest(name = "{0} → {1}")
  @CsvSource({
    "NEW, NEW",
    "NEW, INVESTIGATING",
    "INVESTIGATING, INVESTIGATING",
    "INVESTIGATING, RESOLVED",
    "INVESTIGATING, ON_HOLD"
  })
  @DisplayName("状態遷移図にある遷移は更新できる")
  void shouldAllowTransition(IssueStatus from, IssueStatus to) {
    stubFound(from);
    stubSave();

    service.execute(baseCommand().status(to).build());

    assertThat(captureSaved().getStatus()).isEqualTo(to);
  }

  @ParameterizedTest(name = "{0} → {1}")
  @CsvSource({"NEW, RESOLVED", "NEW, ON_HOLD", "INVESTIGATING, NEW"})
  @DisplayName("状態遷移図に無い遷移はIllegalStateExceptionとなり保存もイベント発行もされない")
  void shouldRejectTransitionNotInStateMachine(IssueStatus from, IssueStatus to) {
    stubFound(from);

    assertThatThrownBy(() -> service.execute(baseCommand().status(to).build()))
        .isInstanceOf(IllegalStateException.class);
    verify(issueRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @ParameterizedTest(name = "現在の状態 {0}")
  @EnumSource(
      value = IssueStatus.class,
      names = {"RESOLVED", "ON_HOLD"})
  @DisplayName("終端状態（解決・保留）の課題は、状態を変えなくても更新できない")
  void shouldRejectUpdateOfTerminalIssue(IssueStatus terminal) {
    stubFound(terminal);

    assertThatThrownBy(() -> service.execute(baseCommand().status(terminal).build()))
        .isInstanceOf(IllegalStateException.class);
    verify(issueRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("背景・影響が空白のとき、nullとして保存される")
  void shouldStoreBlankOptionalFieldsAsNull() {
    stubFound(IssueStatus.NEW);
    stubSave();

    service.execute(baseCommand().background("  ").impact("").build());

    Issue saved = captureSaved();
    assertThat(saved.getBackground()).isNull();
    assertThat(saved.getImpact()).isNull();
  }

  @Test
  @DisplayName("背景・影響を省略したとき、nullで更新される")
  void shouldClearOptionalFieldsWhenOmitted() {
    stubFound(IssueStatus.NEW);
    stubSave();

    service.execute(baseCommand().background(null).impact(null).build());

    Issue saved = captureSaved();
    assertThat(saved.getBackground()).isNull();
    assertThat(saved.getImpact()).isNull();
  }

  @Test
  @DisplayName("課題名がnullのとき、IllegalArgumentExceptionとなりリポジトリは呼ばれない")
  void shouldRejectNullTitle() {
    assertThatThrownBy(() -> service.execute(baseCommand().title(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(issueRepository, eventPublisher);
  }

  @Test
  @DisplayName("課題名が空のとき、IllegalArgumentExceptionとなりリポジトリは呼ばれない")
  void shouldRejectEmptyTitle() {
    assertThatThrownBy(() -> service.execute(baseCommand().title("").build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(issueRepository, eventPublisher);
  }

  @Test
  @DisplayName("課題名が最大文字数ちょうどのとき、更新できる")
  void shouldAcceptTitleAtMaxLength() {
    stubFound(IssueStatus.NEW);
    stubSave();
    String title = "あ".repeat(Issue.TITLE_MAX_LENGTH);

    service.execute(baseCommand().title(title).build());

    assertThat(captureSaved().getTitle()).isEqualTo(title);
  }

  @Test
  @DisplayName("課題名が最大文字数を超えるとき、IllegalArgumentExceptionとなる")
  void shouldRejectTitleOverMaxLength() {
    String title = "あ".repeat(Issue.TITLE_MAX_LENGTH + 1);

    assertThatThrownBy(() -> service.execute(baseCommand().title(title).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(issueRepository, eventPublisher);
  }

  @Test
  @DisplayName("状態がnullのとき、IllegalArgumentExceptionとなりリポジトリは呼ばれない")
  void shouldRejectNullStatus() {
    assertThatThrownBy(() -> service.execute(baseCommand().status(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(issueRepository, eventPublisher);
  }

  @Test
  @DisplayName("課題が存在しないとき、EntityNotFoundExceptionとなる")
  void shouldThrowWhenIssueNotFound() {
    when(issueRepository.findById(issueId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(baseCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    verify(issueRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }
}
