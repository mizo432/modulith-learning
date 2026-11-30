package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.requirementBacklog.spi.IssueUpdated;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssue;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssueStatus;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssueUrgency;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("UpdateRegisteredIssueCommandServiceの単体テスト（UC-BL-002）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UpdateRegisteredIssueCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId ISSUE_ID = SnowflakeId.of(100L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);

  @Mock private RegisteredIssueRepository registeredIssueRepository;

  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;

  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateRegisteredIssueCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new UpdateRegisteredIssueCommandService(
            registeredIssueRepository, scrumTeamSubsetRepository, eventPublisher,
            Clock.systemDefaultZone());
    ScrumTeamSubset team =
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Test Team")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build();
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team));
    RegisteredIssue existing =
        RegisteredIssue.builder()
            .id(ISSUE_ID)
            .scrumTeamId(TEAM_ID)
            .title("集計作業の自動化")
            .details("手作業の集計を自動化したい")
            .impact("リリースが遅れる")
            .background("現行の手作業に時間がかかっている")
            .registrantEmployeeId(MEMBER_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(registeredIssueRepository.findById(ISSUE_ID)).thenReturn(Optional.of(existing));
    when(registeredIssueRepository.save(any(RegisteredIssue.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private UpdateRegisteredIssueCommand command(
      SnowflakeId issueId, String title, String details, SnowflakeId actor) {
    return UpdateRegisteredIssueCommand.builder()
        .issueId(issueId)
        .title(title)
        .details(details)
        .impact("リリースが1週間遅れる")
        .background("現行の手作業に時間がかかっている")
        .status(RegisteredIssueStatus.OPEN)
        .actorEmployeeId(actor)
        .build();
  }

  private UpdateRegisteredIssueCommand commandWithStatus(
      RegisteredIssueStatus status, RegisteredIssueUrgency urgency, SnowflakeId actor) {
    return UpdateRegisteredIssueCommand.builder()
        .issueId(ISSUE_ID)
        .title("集計作業の自動化（改訂）")
        .details("手作業の集計を自動化したい（改訂）")
        .status(status)
        .urgency(urgency)
        .actorEmployeeId(actor)
        .build();
  }

  private RegisteredIssue issueWith(
      RegisteredIssueStatus status, RegisteredIssueUrgency urgency) {
    return RegisteredIssue.builder()
        .id(ISSUE_ID)
        .scrumTeamId(TEAM_ID)
        .title("集計作業の自動化")
        .details("手作業の集計を自動化したい")
        .status(status)
        .urgency(urgency)
        .registrantEmployeeId(MEMBER_ID)
        .createdAt(LocalDateTime.now())
        .updatedAt(LocalDateTime.now())
        .build();
  }

  @Nested
  @DisplayName("更新")
  class UpdateTest {

    @Test
    @DisplayName("チームメンバーが課題を更新したとき、課題が更新されEVT-BL-002が発行されること")
    void shouldUpdateAndPublishEvent() {
      SnowflakeId result =
          service.execute(command(ISSUE_ID, "集計作業の自動化（改訂）", "手作業の集計を自動化したい（改訂）", MEMBER_ID));

      assertThat(result).isEqualTo(ISSUE_ID);
      ArgumentCaptor<RegisteredIssue> captor = ArgumentCaptor.forClass(RegisteredIssue.class);
      verify(registeredIssueRepository).save(captor.capture());
      RegisteredIssue saved = captor.getValue();
      assertThat(saved.getTitle()).isEqualTo("集計作業の自動化（改訂）");
      assertThat(saved.getDetails()).isEqualTo("手作業の集計を自動化したい（改訂）");
      assertThat(saved.getImpact()).isEqualTo("リリースが1週間遅れる");
      assertThat(saved.getBackground()).isEqualTo("現行の手作業に時間がかかっている");
      assertThat(saved.getStatus()).isEqualTo(RegisteredIssueStatus.OPEN);

      ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
      verify(eventPublisher).publishEvent(eventCaptor.capture());
      assertThat(eventCaptor.getValue()).isInstanceOf(IssueUpdated.class);
      IssueUpdated event = (IssueUpdated) eventCaptor.getValue();
      assertThat(event.issueId()).isEqualTo(ISSUE_ID);
      assertThat(event.scrumTeamId()).isEqualTo(TEAM_ID);
      assertThat(event.title()).isEqualTo("集計作業の自動化（改訂）");
      assertThat(event.status()).isEqualTo(RegisteredIssueStatus.OPEN);
      assertThat(event.actorEmployeeId()).isEqualTo(MEMBER_ID);
      assertThat(event.occurredAt()).isNotNull();
    }

    @Test
    @DisplayName("未対応の課題を対応中へ更新したとき、状態が変わりイベントに状態と緊急度が含まれること")
    void shouldTransitionOpenToInProgress() {
      service.execute(
          commandWithStatus(
              RegisteredIssueStatus.IN_PROGRESS, RegisteredIssueUrgency.HIGH, MEMBER_ID));

      ArgumentCaptor<RegisteredIssue> captor = ArgumentCaptor.forClass(RegisteredIssue.class);
      verify(registeredIssueRepository).save(captor.capture());
      RegisteredIssue saved = captor.getValue();
      assertThat(saved.getStatus()).isEqualTo(RegisteredIssueStatus.IN_PROGRESS);
      assertThat(saved.getUrgency()).isEqualTo(RegisteredIssueUrgency.HIGH);

      ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
      verify(eventPublisher).publishEvent(eventCaptor.capture());
      IssueUpdated event = (IssueUpdated) eventCaptor.getValue();
      assertThat(event.status()).isEqualTo(RegisteredIssueStatus.IN_PROGRESS);
      assertThat(event.urgency()).isEqualTo(RegisteredIssueUrgency.HIGH);
    }

    @Test
    @DisplayName("未対応の課題を対応済みへ直接更新したとき、状態遷移エラーになること")
    void shouldRejectOpenToResolved() {
      assertThatThrownBy(
              () ->
                  service.execute(
                      commandWithStatus(RegisteredIssueStatus.RESOLVED, null, MEMBER_ID)))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("OPEN");
      verify(registeredIssueRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("却下した課題を更新したとき、状態遷移エラーになること")
    void shouldRejectUpdateOfRejectedIssue() {
      when(registeredIssueRepository.findById(ISSUE_ID))
          .thenReturn(Optional.of(issueWith(RegisteredIssueStatus.REJECTED, null)));
      assertThatThrownBy(
              () ->
                  service.execute(
                      commandWithStatus(RegisteredIssueStatus.IN_PROGRESS, null, MEMBER_ID)))
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("REJECTED");
      verify(registeredIssueRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("対応済みの課題を対応中へ戻したとき、再オープンできること")
    void shouldReopenResolvedIssue() {
      when(registeredIssueRepository.findById(ISSUE_ID))
          .thenReturn(
              Optional.of(
                  issueWith(RegisteredIssueStatus.RESOLVED, RegisteredIssueUrgency.LOW)));
      service.execute(commandWithStatus(RegisteredIssueStatus.IN_PROGRESS, null, MEMBER_ID));

      ArgumentCaptor<RegisteredIssue> captor = ArgumentCaptor.forClass(RegisteredIssue.class);
      verify(registeredIssueRepository).save(captor.capture());
      assertThat(captor.getValue().getStatus()).isEqualTo(RegisteredIssueStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("更新で緊急度を解除したとき、緊急度が未設定になること")
    void shouldClearUrgencyOnUpdate() {
      when(registeredIssueRepository.findById(ISSUE_ID))
          .thenReturn(
              Optional.of(issueWith(RegisteredIssueStatus.OPEN, RegisteredIssueUrgency.HIGH)));
      service.execute(commandWithStatus(RegisteredIssueStatus.OPEN, null, MEMBER_ID));

      ArgumentCaptor<RegisteredIssue> captor = ArgumentCaptor.forClass(RegisteredIssue.class);
      verify(registeredIssueRepository).save(captor.capture());
      assertThat(captor.getValue().getUrgency()).isNull();
    }

    @Test
    @DisplayName("存在しない課題を更新したとき、エラーになること")
    void shouldRejectUnknownIssue() {
      assertThatThrownBy(
              () -> service.execute(command(SnowflakeId.of(404L), "課題名", "詳細", MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("not found");
      verify(registeredIssueRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("チームメンバーでない従業員が更新したとき、権限エラーになること")
    void shouldDenyOutsider() {
      assertThatThrownBy(() -> service.execute(command(ISSUE_ID, "課題名", "詳細", OUTSIDER_ID)))
          .isInstanceOf(BacklogItemPermissionDeniedException.class);
      verify(registeredIssueRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("課題名が空のとき、更新が拒否されること")
    void shouldRejectEmptyTitle() {
      assertThatThrownBy(() -> service.execute(command(ISSUE_ID, "  ", "詳細", MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("title");
      verify(registeredIssueRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("詳細が2000文字を超えるとき、更新が拒否されること")
    void shouldRejectTooLongDetails() {
      String tooLong = "あ".repeat(RegisteredIssue.DETAILS_MAX_LENGTH + 1);
      assertThatThrownBy(() -> service.execute(command(ISSUE_ID, "課題名", tooLong, MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("details");
      verify(registeredIssueRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }
  }
}
