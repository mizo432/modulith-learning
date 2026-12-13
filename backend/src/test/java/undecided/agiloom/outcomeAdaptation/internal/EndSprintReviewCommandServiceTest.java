package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewEnded;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("Sprint Review終了コマンドサービスの単体テスト（UC-SR-013）")
class EndSprintReviewCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  // Sprint ID と取り違えたことを検出できるよう、チーム ID は別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 12, 17, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintReviewRepository sprintReviewRepository;
  @Mock private ReviewTargetSprintQuery reviewTargetSprintQuery;
  @Mock private ScrumTeamRoleCheck scrumTeamRoleCheck;
  @Mock private ApplicationEventPublisher eventPublisher;

  private EndSprintReviewCommandService service;
  private SprintReview review;

  @BeforeEach
  void setUp() {
    service =
        new EndSprintReviewCommandService(
            sprintReviewRepository,
            reviewTargetSprintQuery,
            scrumTeamRoleCheck,
            eventPublisher,
            FIXED_CLOCK);
    review = SprintReview.start(REVIEW_ID, SPRINT_ID, LocalDate.of(2026, 12, 10), STARTED_AT);
    // 現在の公開操作では開催中へ遷移できないため、状態だけを直接設定する
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.IN_PROGRESS);
  }

  private static EndSprintReviewCommand command() {
    return new EndSprintReviewCommand(SPRINT_ID, ACTOR_ID);
  }

  private void givenReview() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));
  }

  private void givenTarget() {
    when(reviewTargetSprintQuery.findById(SPRINT_ID))
        .thenReturn(Optional.of(new ReviewTargetSprint(SPRINT_ID, SCRUM_TEAM_ID, true)));
  }

  private void givenActorIsPoOrSm(boolean poOrSm) {
    when(scrumTeamRoleCheck.isProductOwnerOrScrumMaster(SCRUM_TEAM_ID, ACTOR_ID))
        .thenReturn(poOrSm);
  }

  private void givenEndable() {
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(true);
    when(sprintReviewRepository.save(any(SprintReview.class))).thenAnswer(i -> i.getArgument(0));
  }

  private void assertNothingSavedOrPublished() {
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  // ---- 正常系 ----

  @Test
  @DisplayName("PO/SMが開催中のReviewを終了したとき、完了（COMPLETED）・更新日時はClockの現在時刻で保存し、Sprint ReviewのIDを返す（基本フロー6・7、後置条件1）")
  void shouldSaveCompletedReview() {
    givenEndable();

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(REVIEW_ID);
    ArgumentCaptor<SprintReview> captor = ArgumentCaptor.forClass(SprintReview.class);
    verify(sprintReviewRepository).save(captor.capture());
    SprintReview saved = captor.getValue();
    assertThat(saved.getId()).isEqualTo(REVIEW_ID);
    assertThat(saved.getStatus()).isEqualTo(SprintReviewStatus.COMPLETED);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("終了したとき、保存の後にSprintReviewEnded（EVT-SR-013）を1回発行し、ID・対象Sprint・終了した従業員・終了日時を含む（後置条件3）")
  void shouldPublishSprintReviewEndedAfterSave() {
    givenEndable();

    service.execute(command());

    InOrder order = inOrder(sprintReviewRepository, eventPublisher);
    order.verify(sprintReviewRepository).save(any(SprintReview.class));
    ArgumentCaptor<SprintReviewEnded> captor = ArgumentCaptor.forClass(SprintReviewEnded.class);
    order.verify(eventPublisher).publishEvent(captor.capture());
    SprintReviewEnded event = captor.getValue();
    assertThat(event.sprintReviewId()).isEqualTo(REVIEW_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.endedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.endedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("終了したとき、イベントの終了日時は保存したReviewの更新日時と同じ値である")
  void shouldUseSameTimeForUpdatedAtAndEndedAt() {
    givenEndable();

    service.execute(command());

    ArgumentCaptor<SprintReview> reviewCaptor = ArgumentCaptor.forClass(SprintReview.class);
    verify(sprintReviewRepository).save(reviewCaptor.capture());
    ArgumentCaptor<SprintReviewEnded> eventCaptor = ArgumentCaptor.forClass(SprintReviewEnded.class);
    verify(eventPublisher).publishEvent(eventCaptor.capture());
    assertThat(eventCaptor.getValue().endedAt()).isEqualTo(reviewCaptor.getValue().getUpdatedAt());
  }

  @Test
  @DisplayName("権限はSprintのチームID（Sprint IDではない）と操作者で照会する（制約1）")
  void shouldCheckRoleWithScrumTeamOfSprint() {
    givenEndable();

    service.execute(command());

    verify(scrumTeamRoleCheck).isProductOwnerOrScrumMaster(SCRUM_TEAM_ID, ACTOR_ID);
  }

  // ---- 拒否 ----

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、EntityNotFoundExceptionとなり、何も保存・発行しない")
  void shouldRejectWhenReviewMissing() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("対象Sprintが存在しないとき、EntityNotFoundExceptionとなり、何も保存・発行しない")
  void shouldRejectWhenSprintMissing() {
    givenReview();
    when(reviewTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者がPO/SMでないとき、SprintReviewPermissionDeniedExceptionとなり、状態は変わらず、何も保存・発行しない（制約1）")
  void shouldRejectWhenNotPoOrSm() {
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.IN_PROGRESS);
    assertNothingSavedOrPublished();
  }

  @ParameterizedTest(name = "PO/SMでない操作者は、{0} のReviewでも状態より先に権限で拒否される")
  @EnumSource(value = SprintReviewStatus.class, names = "IN_PROGRESS", mode = EnumSource.Mode.EXCLUDE)
  @DisplayName("操作者がPO/SMでなく、Reviewも開催中でないとき、権限の拒否が状態の拒否より先になる（権限のない操作者に状態を明かさない）")
  void shouldCheckPermissionBeforeStatus(SprintReviewStatus status) {
    ReflectionTestUtils.setField(review, "status", status);
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @ParameterizedTest(name = "{0} のReviewは終了できない")
  @EnumSource(value = SprintReviewStatus.class, names = "IN_PROGRESS", mode = EnumSource.Mode.EXCLUDE)
  @DisplayName("Reviewが開催中でないとき、IllegalStateExceptionとなり、状態は変わらず、何も保存・発行しない（前置条件「実施中」）")
  void shouldRejectWhenNotInProgress(SprintReviewStatus status) {
    ReflectionTestUtils.setField(review, "status", status);
    givenReview();
    givenTarget();
    givenActorIsPoOrSm(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class);
    assertThat(review.getStatus()).isEqualTo(status);
    assertNothingSavedOrPublished();
  }
}
