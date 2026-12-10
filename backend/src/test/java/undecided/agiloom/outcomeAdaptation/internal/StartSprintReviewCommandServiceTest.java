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
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStarted;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("Sprint Review開始コマンドサービスの単体テスト（UC-SR-001）")
class StartSprintReviewCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  // Sprint ID と取り違えたことを検出できるよう、チーム ID は別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintReviewRepository sprintReviewRepository;
  @Mock private ReviewTargetSprintQuery reviewTargetSprintQuery;
  @Mock private ScrumTeamRoleCheck scrumTeamRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private StartSprintReviewCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new StartSprintReviewCommandService(
            sprintReviewRepository,
            reviewTargetSprintQuery,
            scrumTeamRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private static StartSprintReviewCommand command() {
    return new StartSprintReviewCommand(SPRINT_ID, ACTOR_ID);
  }

  private void givenTarget(boolean ended) {
    when(reviewTargetSprintQuery.findById(SPRINT_ID))
        .thenReturn(Optional.of(new ReviewTargetSprint(SPRINT_ID, SCRUM_TEAM_ID, ended)));
  }

  private void givenActorIsPoOrSm(boolean allowed) {
    when(scrumTeamRoleCheck.isProductOwnerOrScrumMaster(SCRUM_TEAM_ID, ACTOR_ID))
        .thenReturn(allowed);
  }

  private void givenStartable() {
    givenTarget(true);
    givenActorIsPoOrSm(true);
    when(sprintReviewRepository.existsBySprintId(SPRINT_ID)).thenReturn(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(REVIEW_ID);
    when(sprintReviewRepository.save(any(SprintReview.class))).thenAnswer(i -> i.getArgument(0));
  }

  private void assertNothingSavedOrPublished() {
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("終了済みSprintをPO/SMが開始したとき、Snowflake IDで採番し準備中で保存してIDを返す")
  void shouldSavePreparingSprintReview() {
    givenStartable();

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(REVIEW_ID);
    ArgumentCaptor<SprintReview> captor = ArgumentCaptor.forClass(SprintReview.class);
    verify(sprintReviewRepository).save(captor.capture());
    SprintReview saved = captor.getValue();
    assertThat(saved.getId()).isEqualTo(REVIEW_ID);
    assertThat(saved.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(saved.getStatus()).isEqualTo(SprintReviewStatus.PREPARING);
    assertThat(saved.getReviewDate()).isEqualTo(LocalDate.of(2026, 12, 10));
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getDeletedAt()).isNull();
  }

  @Test
  @DisplayName("開始したとき、保存の後にSprintReviewStarted（EVT-SR-001）を1回発行する")
  void shouldPublishSprintReviewStartedAfterSave() {
    givenStartable();

    service.execute(command());

    InOrder order = inOrder(sprintReviewRepository, eventPublisher);
    order.verify(sprintReviewRepository).save(any(SprintReview.class));
    ArgumentCaptor<SprintReviewStarted> captor =
        ArgumentCaptor.forClass(SprintReviewStarted.class);
    order.verify(eventPublisher).publishEvent(captor.capture());
    SprintReviewStarted event = captor.getValue();
    assertThat(event.sprintReviewId()).isEqualTo(REVIEW_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.startedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.startedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("対象Sprintが存在しない（論理削除済みを含む）とき、EntityNotFoundExceptionとなり保存しない")
  void shouldThrowNotFoundWhenSprintMissing() {
    when(reviewTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("1001");
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者が対象チームのPO/SMでないとき、権限エラーとなり保存しない（UC-SR-001 制約3）")
  void shouldRejectWhenActorIsNotPoOrSm() {
    givenTarget(true);
    givenActorIsPoOrSm(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("PO/SMでない操作者が終了前のSprintを開始しようとしたとき、権限エラーを先に返す（判定順: 403 → 409）")
  void shouldCheckPermissionBeforeEnded() {
    givenTarget(false);
    givenActorIsPoOrSm(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("対象Sprintが終了していないとき、IllegalStateExceptionとなり保存しない（UC-SR-001 制約1）")
  void shouldRejectWhenSprintNotEnded() {
    givenTarget(false);
    givenActorIsPoOrSm(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .isNotInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("Sprint Reviewが既にあるとき、IllegalStateExceptionとなり保存しない（UC-SR-001 制約2）")
  void shouldRejectWhenAlreadyStarted() {
    givenTarget(true);
    givenActorIsPoOrSm(true);
    when(sprintReviewRepository.existsBySprintId(SPRINT_ID)).thenReturn(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("already");
    assertNothingSavedOrPublished();
  }
}
