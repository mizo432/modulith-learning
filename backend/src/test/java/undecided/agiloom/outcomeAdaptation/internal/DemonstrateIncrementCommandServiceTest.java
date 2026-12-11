package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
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
import undecided.agiloom.outcomeAdaptation.spi.DemoOutcome;
import undecided.agiloom.outcomeAdaptation.spi.IncrementDemonstrated;
import undecided.agiloom.outcomeAdaptation.spi.ReviewScrumTeam;
import undecided.agiloom.outcomeAdaptation.spi.ReviewScrumTeamQuery;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogQuery;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewDemoTarget;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("インクリメントデモコマンドサービスの単体テスト（UC-SR-006）")
class DemonstrateIncrementCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  // Sprint ID と取り違えたことを検出できるよう、チーム ID は別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(8999L);
  private static final SnowflakeId SEARCH_TARGET_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId EXPORT_TARGET_ID = SnowflakeId.of(9002L);
  private static final SnowflakeId SEARCH_ITEM_ID = SnowflakeId.of(3001L);
  private static final SnowflakeId EXPORT_ITEM_ID = SnowflakeId.of(3002L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime PREPARED_AT = LocalDateTime.of(2026, 12, 11, 15, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 12, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintReviewRepository sprintReviewRepository;
  @Mock private ReviewTargetSprintQuery reviewTargetSprintQuery;
  @Mock private ReviewScrumTeamQuery reviewScrumTeamQuery;
  @Mock private ReviewSprintBacklogQuery reviewSprintBacklogQuery;
  @Mock private ApplicationEventPublisher eventPublisher;

  private DemonstrateIncrementCommandService service;
  private SprintReview review;

  @BeforeEach
  void setUp() {
    service =
        new DemonstrateIncrementCommandService(
            sprintReviewRepository,
            reviewTargetSprintQuery,
            reviewScrumTeamQuery,
            reviewSprintBacklogQuery,
            eventPublisher,
            FIXED_CLOCK);
    review = SprintReview.start(REVIEW_ID, SPRINT_ID, LocalDate.of(2026, 12, 12), STARTED_AT);
    review.prepare(
        null,
        List.of(
            SprintReviewDemoTarget.create(
                SEARCH_TARGET_ID, "検索機能", "全文検索のデモ", SEARCH_ITEM_ID),
            SprintReviewDemoTarget.create(
                EXPORT_TARGET_ID, "CSV出力", "CSV出力のデモ", EXPORT_ITEM_ID)),
        List.of(),
        PREPARED_AT);
    // 開催中への遷移は UC-SR-006 の範囲外のため、状態を直接設定する
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.IN_PROGRESS);
  }

  private static DemonstrateIncrementCommand command(
      SnowflakeId actorId,
      SnowflakeId demoTargetId,
      @Nullable String description,
      DemoOutcome outcome,
      @Nullable String result,
      @Nullable String failureReason) {
    return new DemonstrateIncrementCommand(
        SPRINT_ID, demoTargetId, actorId, description, outcome, result, failureReason);
  }

  private static DemonstrateIncrementCommand succeededCommand(SnowflakeId actorId) {
    return command(
        actorId,
        SEARCH_TARGET_ID,
        "キーワード検索を実演",
        DemoOutcome.SUCCEEDED,
        "検索結果が1秒以内に表示された",
        null);
  }

  private static DemonstrateIncrementCommand failedCommand() {
    return command(
        DEVELOPER_ID,
        SEARCH_TARGET_ID,
        null,
        DemoOutcome.FAILED,
        "検索結果が表示されなかった",
        "検索インデックスが未作成だった");
  }

  private SprintReviewDemoTarget target(SnowflakeId id) {
    return review.getDemoTargets().stream()
        .filter(target -> target.getId().equals(id))
        .findFirst()
        .orElseThrow();
  }

  private void givenReview() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));
  }

  private void givenTarget() {
    when(reviewTargetSprintQuery.findById(SPRINT_ID))
        .thenReturn(Optional.of(new ReviewTargetSprint(SPRINT_ID, SCRUM_TEAM_ID, true)));
  }

  /** PO・SM もメンバーに登録されているチーム（メンバーに含まれても PO・SM は開発者ではない）。 */
  private void givenTeam() {
    when(reviewScrumTeamQuery.findById(SCRUM_TEAM_ID))
        .thenReturn(
            Optional.of(
                new ReviewScrumTeam(
                    SCRUM_TEAM_ID, PO_ID, SM_ID, List.of(PO_ID, SM_ID, DEVELOPER_ID))));
  }

  private void givenBacklog(ReviewSprintBacklogItem... items) {
    when(reviewSprintBacklogQuery.findBySprintId(SPRINT_ID)).thenReturn(List.of(items));
  }

  private void givenDoneBacklog() {
    givenBacklog(
        new ReviewSprintBacklogItem(SEARCH_ITEM_ID, true),
        new ReviewSprintBacklogItem(EXPORT_ITEM_ID, true));
  }

  /** 存在・権限・状態を満たした状態。 */
  private void givenDemonstrable() {
    givenReview();
    givenTarget();
    givenTeam();
  }

  private void givenSavable() {
    givenDemonstrable();
    givenDoneBacklog();
    when(sprintReviewRepository.save(any(SprintReview.class))).thenAnswer(i -> i.getArgument(0));
  }

  private void assertNothingRecordedSavedOrPublished() {
    for (SprintReviewDemoTarget target : review.getDemoTargets()) {
      assertThat(target.getDemoOutcome()).isNull();
      assertThat(target.getDemonstratedAt()).isNull();
    }
    assertThat(review.getUpdatedAt()).isEqualTo(PREPARED_AT);
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  // ---- 正常系 ----

  @Test
  @DisplayName("開発者が成功したデモを記録したとき、選んだデモ対象に記録して保存し、ReviewのIDを返す（基本フロー2〜6、後置条件1）")
  void shouldRecordAndSaveSucceededDemo() {
    givenSavable();

    SnowflakeId id = service.execute(succeededCommand(DEVELOPER_ID));

    assertThat(id).isEqualTo(REVIEW_ID);
    ArgumentCaptor<SprintReview> captor = ArgumentCaptor.forClass(SprintReview.class);
    verify(sprintReviewRepository).save(captor.capture());
    SprintReviewDemoTarget saved =
        captor.getValue().findDemoTarget(SEARCH_TARGET_ID).orElseThrow();
    assertThat(saved.getDescription()).isEqualTo("キーワード検索を実演");
    assertThat(saved.getDemoOutcome()).isEqualTo(DemoOutcome.SUCCEEDED);
    assertThat(saved.getDemoResult()).isEqualTo("検索結果が1秒以内に表示された");
    assertThat(saved.getFailureReason()).isNull();
    // 実施日時は Clock から取得する
    assertThat(saved.getDemonstratedAt()).isEqualTo(FIXED_TIME);
    assertThat(captor.getValue().getUpdatedAt()).isEqualTo(FIXED_TIME);
    // 選ばなかったデモ対象には記録しない
    assertThat(target(EXPORT_TARGET_ID).getDemoOutcome()).isNull();
  }

  @Test
  @DisplayName("デモを記録したとき、保存の後にIncrementDemonstrated（EVT-SR-006）を1回発行する（後置条件2）")
  void shouldPublishIncrementDemonstratedAfterSave() {
    givenSavable();

    service.execute(succeededCommand(DEVELOPER_ID));

    InOrder order = inOrder(sprintReviewRepository, eventPublisher);
    order.verify(sprintReviewRepository).save(any(SprintReview.class));
    ArgumentCaptor<IncrementDemonstrated> captor =
        ArgumentCaptor.forClass(IncrementDemonstrated.class);
    order.verify(eventPublisher).publishEvent(captor.capture());
    IncrementDemonstrated event = captor.getValue();
    assertThat(event.demoTargetId()).isEqualTo(SEARCH_TARGET_ID);
    assertThat(event.sprintReviewId()).isEqualTo(REVIEW_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.incrementName()).isEqualTo("検索機能");
    assertThat(event.outcome()).isEqualTo(DemoOutcome.SUCCEEDED);
    assertThat(event.result()).isEqualTo("検索結果が1秒以内に表示された");
    assertThat(event.failureReason()).isNull();
    assertThat(event.demonstratedBy()).isEqualTo(DEVELOPER_ID);
    assertThat(event.demonstratedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("失敗したデモを記録したとき、失敗と失敗の理由を保存し、イベントにも含める（代替フロー4a）")
  void shouldRecordFailedDemoAndPublish() {
    givenSavable();

    service.execute(failedCommand());

    SprintReviewDemoTarget saved = target(SEARCH_TARGET_ID);
    assertThat(saved.getDemoOutcome()).isEqualTo(DemoOutcome.FAILED);
    assertThat(saved.getFailureReason()).isEqualTo("検索インデックスが未作成だった");
    assertThat(saved.getDemoResult()).isEqualTo("検索結果が表示されなかった");
    // 説明を省略したときは準備時の説明を残す
    assertThat(saved.getDescription()).isEqualTo("全文検索のデモ");
    ArgumentCaptor<IncrementDemonstrated> captor =
        ArgumentCaptor.forClass(IncrementDemonstrated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue().outcome()).isEqualTo(DemoOutcome.FAILED);
    assertThat(captor.getValue().failureReason()).isEqualTo("検索インデックスが未作成だった");
  }

  @Test
  @DisplayName("2件目のデモ対象を選んだとき、そのデモ対象に記録し、イベントもそのデモ対象を示す（代替フロー2a）")
  void shouldRecordSelectedSecondTarget() {
    givenSavable();

    service.execute(
        command(DEVELOPER_ID, EXPORT_TARGET_ID, null, DemoOutcome.SUCCEEDED, "出力できた", null));

    assertThat(target(EXPORT_TARGET_ID).getDemoOutcome()).isEqualTo(DemoOutcome.SUCCEEDED);
    assertThat(target(SEARCH_TARGET_ID).getDemoOutcome()).isNull();
    ArgumentCaptor<IncrementDemonstrated> captor =
        ArgumentCaptor.forClass(IncrementDemonstrated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue().demoTargetId()).isEqualTo(EXPORT_TARGET_ID);
    assertThat(captor.getValue().incrementName()).isEqualTo("CSV出力");
  }

  // ---- 404・403・409（判定順） ----

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、EntityNotFoundExceptionとなり何も保存しない")
  void shouldThrowNotFoundWhenReviewNotStarted() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(succeededCommand(DEVELOPER_ID)))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("1001");
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("対象Sprintが存在しない（論理削除済みを含む）とき、EntityNotFoundExceptionとなり何も保存しない")
  void shouldThrowNotFoundWhenSprintMissing() {
    givenReview();
    when(reviewTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(succeededCommand(DEVELOPER_ID)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingRecordedSavedOrPublished();
  }

  @Test
  @DisplayName("対象Sprintのスクラムチームが存在しないとき、EntityNotFoundExceptionとなり何も保存しない")
  void shouldThrowNotFoundWhenTeamMissing() {
    givenReview();
    givenTarget();
    when(reviewScrumTeamQuery.findById(SCRUM_TEAM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(succeededCommand(DEVELOPER_ID)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingRecordedSavedOrPublished();
  }

  @Test
  @DisplayName("操作者がPOのとき、メンバーに登録されていても権限エラーとなり何も保存しない（関連アクター ACT-04 のみ）")
  void shouldRejectProductOwner() {
    givenDemonstrable();

    assertThatThrownBy(() -> service.execute(succeededCommand(PO_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingRecordedSavedOrPublished();
  }

  @Test
  @DisplayName("操作者がSMのとき、メンバーに登録されていても権限エラーとなり何も保存しない（関連アクター ACT-04 のみ）")
  void shouldRejectScrumMaster() {
    givenDemonstrable();

    assertThatThrownBy(() -> service.execute(succeededCommand(SM_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingRecordedSavedOrPublished();
  }

  @Test
  @DisplayName("操作者がチームのメンバーでないとき、権限エラーとなり何も保存しない")
  void shouldRejectOutsider() {
    givenDemonstrable();

    assertThatThrownBy(() -> service.execute(succeededCommand(OUTSIDER_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingRecordedSavedOrPublished();
  }

  @Test
  @DisplayName("開発者でない操作者が開催中でないReviewにデモを記録しようとしたとき、権限エラーを先に返す（判定順: 403 → 409）")
  void shouldCheckPermissionBeforeStatus() {
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.COMPLETED);
    givenDemonstrable();

    assertThatThrownBy(() -> service.execute(succeededCommand(PO_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @ParameterizedTest(name = "{0} のSprint Reviewにはデモを記録できない")
  @EnumSource(
      value = SprintReviewStatus.class,
      names = {"NOT_PREPARED", "PREPARING", "PREPARED", "COMPLETED"})
  @DisplayName("開催中でないReviewにデモを記録したとき、IllegalStateExceptionとなり何も保存しない（前置条件）")
  void shouldRejectWhenNotInProgress(SprintReviewStatus status) {
    ReflectionTestUtils.setField(review, "status", status);
    givenDemonstrable();
    // 状態の判定より後の照合が先に行われても、この判定の結果を変えないよう lenient にする
    lenient()
        .when(reviewSprintBacklogQuery.findBySprintId(SPRINT_ID))
        .thenReturn(
            List.of(
                new ReviewSprintBacklogItem(SEARCH_ITEM_ID, true),
                new ReviewSprintBacklogItem(EXPORT_ITEM_ID, true)));

    assertThatThrownBy(() -> service.execute(succeededCommand(DEVELOPER_ID)))
        .isInstanceOf(IllegalStateException.class)
        .isNotInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingRecordedSavedOrPublished();
  }

  @Test
  @DisplayName("準備完了のReviewに準備していないデモ対象を指定したとき、状態不整合（409）を先に返す（判定順: 409 → デモ対象の404）")
  void shouldCheckStatusBeforeDemoTarget() {
    ReflectionTestUtils.setField(review, "status", SprintReviewStatus.PREPARED);
    givenDemonstrable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        DEVELOPER_ID,
                        SnowflakeId.of(9999L),
                        null,
                        DemoOutcome.SUCCEEDED,
                        null,
                        null)))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("このReviewに準備していないデモ対象のIDを指定したとき、EntityNotFoundExceptionとなり何も保存しない（前置条件）")
  void shouldThrowNotFoundWhenDemoTargetNotPrepared() {
    givenDemonstrable();
    lenient().when(reviewSprintBacklogQuery.findBySprintId(SPRINT_ID)).thenReturn(List.of());

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        DEVELOPER_ID,
                        SnowflakeId.of(9999L),
                        null,
                        DemoOutcome.SUCCEEDED,
                        null,
                        null)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingRecordedSavedOrPublished();
  }

  // ---- DoD の照合（制約1） ----

  @Test
  @DisplayName("デモ対象のSprint Backlog項目が記録時点で完了（DONE）でないとき、IllegalArgumentExceptionとなり何も保存しない（制約1）")
  void shouldRejectWhenItemNoLongerDone() {
    givenDemonstrable();
    givenBacklog(
        new ReviewSprintBacklogItem(SEARCH_ITEM_ID, false),
        new ReviewSprintBacklogItem(EXPORT_ITEM_ID, true));

    assertThatThrownBy(() -> service.execute(succeededCommand(DEVELOPER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingRecordedSavedOrPublished();
  }

  @Test
  @DisplayName("デモ対象のSprint Backlog項目がSprint Backlogにない（論理削除済み）とき、IllegalArgumentExceptionとなり何も保存しない（制約1）")
  void shouldRejectWhenItemRemovedFromBacklog() {
    givenDemonstrable();
    givenBacklog(new ReviewSprintBacklogItem(EXPORT_ITEM_ID, true));

    assertThatThrownBy(() -> service.execute(succeededCommand(DEVELOPER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingRecordedSavedOrPublished();
  }

  @Test
  @DisplayName("ほかのデモ対象の項目が完了でなくても、選んだデモ対象の項目が完了なら記録できる")
  void shouldCheckOnlySelectedTargetItem() {
    givenDemonstrable();
    givenBacklog(
        new ReviewSprintBacklogItem(SEARCH_ITEM_ID, true),
        new ReviewSprintBacklogItem(EXPORT_ITEM_ID, false));
    when(sprintReviewRepository.save(any(SprintReview.class))).thenAnswer(i -> i.getArgument(0));

    service.execute(succeededCommand(DEVELOPER_ID));

    assertThat(target(SEARCH_TARGET_ID).getDemoOutcome()).isEqualTo(DemoOutcome.SUCCEEDED);
  }

  // ---- 成否と失敗の理由の照合 ----

  @Test
  @DisplayName("失敗（FAILED）で失敗の理由がないとき、IllegalArgumentExceptionとなり何も保存しない（代替フロー4a）")
  void shouldRejectFailedWithoutReason() {
    givenDemonstrable();
    lenient()
        .when(reviewSprintBacklogQuery.findBySprintId(SPRINT_ID))
        .thenReturn(List.of(new ReviewSprintBacklogItem(SEARCH_ITEM_ID, true)));

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        DEVELOPER_ID, SEARCH_TARGET_ID, null, DemoOutcome.FAILED, "失敗", " ")))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingRecordedSavedOrPublished();
  }

  @Test
  @DisplayName("成功（SUCCEEDED）で失敗の理由を指定したとき、IllegalArgumentExceptionとなり何も保存しない")
  void shouldRejectSucceededWithFailureReason() {
    givenDemonstrable();
    lenient()
        .when(reviewSprintBacklogQuery.findBySprintId(SPRINT_ID))
        .thenReturn(List.of(new ReviewSprintBacklogItem(SEARCH_ITEM_ID, true)));

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        DEVELOPER_ID,
                        SEARCH_TARGET_ID,
                        null,
                        DemoOutcome.SUCCEEDED,
                        "表示された",
                        "インデックス未作成")))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingRecordedSavedOrPublished();
  }
}
