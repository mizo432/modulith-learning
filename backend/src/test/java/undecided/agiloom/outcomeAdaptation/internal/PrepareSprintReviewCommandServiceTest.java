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
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogQuery;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewDemoTarget;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewIncompleteItem;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewPrepared;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("Sprint Review準備コマンドサービスの単体テスト（UC-SR-002）")
class PrepareSprintReviewCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  // Sprint ID と取り違えたことを検出できるよう、チーム ID は別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId DONE_ITEM_ID = SnowflakeId.of(3001L);
  private static final SnowflakeId NOT_DONE_ITEM_ID = SnowflakeId.of(3002L);
  private static final SnowflakeId UNKNOWN_ITEM_ID = SnowflakeId.of(3999L);
  private static final SnowflakeId CHILD_ID_1 = SnowflakeId.of(9001L);
  private static final SnowflakeId CHILD_ID_2 = SnowflakeId.of(9002L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 11, 15, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintReviewRepository sprintReviewRepository;
  @Mock private ReviewTargetSprintQuery reviewTargetSprintQuery;
  @Mock private ReviewSprintBacklogQuery reviewSprintBacklogQuery;
  @Mock private ScrumTeamRoleCheck scrumTeamRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private PrepareSprintReviewCommandService service;
  private SprintReview review;

  @BeforeEach
  void setUp() {
    service =
        new PrepareSprintReviewCommandService(
            sprintReviewRepository,
            reviewTargetSprintQuery,
            reviewSprintBacklogQuery,
            scrumTeamRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
    review = SprintReview.start(REVIEW_ID, SPRINT_ID, LocalDate.of(2026, 12, 10), STARTED_AT);
  }

  private static PrepareSprintReviewCommand.DemoTarget demo(
      String incrementName, SnowflakeId sprintBacklogItemId) {
    return new PrepareSprintReviewCommand.DemoTarget(
        incrementName, "デモの説明", sprintBacklogItemId);
  }

  private static PrepareSprintReviewCommand.IncompleteItem incomplete(
      SnowflakeId sprintBacklogItemId, String reason) {
    return new PrepareSprintReviewCommand.IncompleteItem(sprintBacklogItemId, reason);
  }

  private static PrepareSprintReviewCommand command(
      @Nullable String summary,
      List<PrepareSprintReviewCommand.DemoTarget> demoTargets,
      List<PrepareSprintReviewCommand.IncompleteItem> incompleteItems,
      boolean proceedWithoutDemo) {
    return new PrepareSprintReviewCommand(
        SPRINT_ID, ACTOR_ID, summary, demoTargets, incompleteItems, proceedWithoutDemo);
  }

  /** DONE の項目をデモ対象にし、DONE でない項目に理由を付けた、受け付けられる準備内容。 */
  private static PrepareSprintReviewCommand validCommand() {
    return command(
        "検索機能を完成させた",
        List.of(demo("検索機能", DONE_ITEM_ID)),
        List.of(incomplete(NOT_DONE_ITEM_ID, "外部APIの仕様確定待ち")),
        false);
  }

  private void givenReview() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));
  }

  private void givenTarget() {
    when(reviewTargetSprintQuery.findById(SPRINT_ID))
        .thenReturn(Optional.of(new ReviewTargetSprint(SPRINT_ID, SCRUM_TEAM_ID, true)));
  }

  private void givenActorIsTeamMember(boolean member) {
    when(scrumTeamRoleCheck.isTeamMember(SCRUM_TEAM_ID, ACTOR_ID)).thenReturn(member);
  }

  /** 照合で使う Sprint Backlog。判定順の確認で照合まで到達しないケースもあるため lenient にする。 */
  private void givenBacklog() {
    lenient()
        .when(reviewSprintBacklogQuery.findBySprintId(SPRINT_ID))
        .thenReturn(
            List.of(
                new ReviewSprintBacklogItem(DONE_ITEM_ID, true),
                new ReviewSprintBacklogItem(NOT_DONE_ITEM_ID, false)));
  }

  /** 状態と権限は満たし、照合だけが結果を決める状態。 */
  private void givenPreparable() {
    givenReview();
    givenTarget();
    givenActorIsTeamMember(true);
    givenBacklog();
  }

  private void givenSavable() {
    givenPreparable();
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(CHILD_ID_1, CHILD_ID_2);
    when(sprintReviewRepository.save(any(SprintReview.class))).thenAnswer(i -> i.getArgument(0));
  }

  private void assertNothingPreparedSavedOrPublished() {
    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.PREPARING);
    assertThat(review.getDemoTargets()).isEmpty();
    assertThat(review.getIncompleteItems()).isEmpty();
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  // ---- 正常系 ----

  @Test
  @DisplayName("チームメンバーが準備したとき、準備完了になり、成果・デモ対象・未完了理由を保存してIDを返す（後置条件1・2）")
  void shouldSavePreparedSprintReview() {
    givenSavable();

    SnowflakeId id = service.execute(validCommand());

    assertThat(id).isEqualTo(REVIEW_ID);
    ArgumentCaptor<SprintReview> captor = ArgumentCaptor.forClass(SprintReview.class);
    verify(sprintReviewRepository).save(captor.capture());
    SprintReview saved = captor.getValue();
    assertThat(saved.getStatus()).isEqualTo(SprintReviewStatus.PREPARED);
    assertThat(saved.getSummary()).isEqualTo("検索機能を完成させた");
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getDemoTargets())
        .singleElement()
        .satisfies(
            target -> {
              assertThat(target.getIncrementName()).isEqualTo("検索機能");
              assertThat(target.getDescription()).isEqualTo("デモの説明");
              assertThat(target.getSprintBacklogItemId()).isEqualTo(DONE_ITEM_ID);
            });
    assertThat(saved.getIncompleteItems())
        .singleElement()
        .satisfies(
            item -> {
              assertThat(item.getSprintBacklogItemId()).isEqualTo(NOT_DONE_ITEM_ID);
              assertThat(item.getReason()).isEqualTo("外部APIの仕様確定待ち");
            });
  }

  @Test
  @DisplayName("準備したとき、デモ対象と未完了理由のIDはSnowflake IDで採番する")
  void shouldAssignSnowflakeIdsToChildren() {
    givenSavable();

    service.execute(validCommand());

    ArgumentCaptor<SprintReview> captor = ArgumentCaptor.forClass(SprintReview.class);
    verify(sprintReviewRepository).save(captor.capture());
    List<SnowflakeId> childIds =
        List.of(
            captor.getValue().getDemoTargets().stream()
                .map(SprintReviewDemoTarget::getId)
                .findFirst()
                .orElseThrow(),
            captor.getValue().getIncompleteItems().stream()
                .map(SprintReviewIncompleteItem::getId)
                .findFirst()
                .orElseThrow());
    assertThat(childIds).containsExactlyInAnyOrder(CHILD_ID_1, CHILD_ID_2);
  }

  @Test
  @DisplayName("準備したとき、保存の後にSprintReviewPrepared（EVT-SR-002）を1回発行する（後置条件3）")
  void shouldPublishSprintReviewPreparedAfterSave() {
    givenSavable();

    service.execute(validCommand());

    InOrder order = inOrder(sprintReviewRepository, eventPublisher);
    order.verify(sprintReviewRepository).save(any(SprintReview.class));
    ArgumentCaptor<SprintReviewPrepared> captor =
        ArgumentCaptor.forClass(SprintReviewPrepared.class);
    order.verify(eventPublisher).publishEvent(captor.capture());
    SprintReviewPrepared event = captor.getValue();
    assertThat(event.sprintReviewId()).isEqualTo(REVIEW_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.preparedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.preparedAt()).isEqualTo(FIXED_TIME);
    assertThat(event.summary()).isEqualTo("検索機能を完成させた");
    assertThat(event.demoTargetIncrementNames()).containsExactly("検索機能");
  }

  @Test
  @DisplayName("成果を指定しなくても準備できる（成果は任意）")
  void shouldAllowMissingSummary() {
    givenSavable();

    service.execute(
        command(
            null,
            List.of(demo("検索機能", DONE_ITEM_ID)),
            List.of(incomplete(NOT_DONE_ITEM_ID, "外部APIの仕様確定待ち")),
            false));

    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.PREPARED);
    assertThat(review.getSummary()).isNull();
  }

  @Test
  @DisplayName("デモ対象がなくても、ユーザーが確認済み（proceedWithoutDemo=true）なら準備できる（代替フロー5a）")
  void shouldPrepareWithoutDemoWhenConfirmed() {
    givenPreparable();
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(CHILD_ID_1);
    when(sprintReviewRepository.save(any(SprintReview.class))).thenAnswer(i -> i.getArgument(0));

    service.execute(
        command(null, List.of(), List.of(incomplete(NOT_DONE_ITEM_ID, "外部APIの仕様確定待ち")), true));

    assertThat(review.getStatus()).isEqualTo(SprintReviewStatus.PREPARED);
    assertThat(review.getDemoTargets()).isEmpty();
    ArgumentCaptor<SprintReviewPrepared> captor =
        ArgumentCaptor.forClass(SprintReviewPrepared.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue().demoTargetIncrementNames()).isEmpty();
  }

  // ---- 404・403・409（判定順） ----

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、EntityNotFoundExceptionとなり何も保存しない（前置条件）")
  void shouldThrowNotFoundWhenReviewNotStarted() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(validCommand()))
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

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingPreparedSavedOrPublished();
  }

  @Test
  @DisplayName("操作者が対象チームのPO・SM・開発者でないとき、権限エラーとなり何も保存しない（SR-02 制約1）")
  void shouldRejectWhenActorIsNotTeamMember() {
    givenReview();
    givenTarget();
    givenActorIsTeamMember(false);

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingPreparedSavedOrPublished();
  }

  @Test
  @DisplayName("メンバーでない操作者が準備完了のReviewを準備しようとしたとき、権限エラーを先に返す（判定順: 403 → 409）")
  void shouldCheckPermissionBeforeStatus() {
    review.prepare("準備済み", List.of(), List.of(), STARTED_AT);
    givenReview();
    givenTarget();
    givenActorIsTeamMember(false);

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("準備完了のReviewを再び準備したとき、IllegalStateExceptionとなり最初の準備内容が保たれる（TR-SR-02）")
  void shouldRejectWhenAlreadyPrepared() {
    review.prepare("1回目", List.of(), List.of(), STARTED_AT);
    givenPreparable();

    assertThatThrownBy(() -> service.execute(validCommand()))
        .isInstanceOf(IllegalStateException.class)
        .isNotInstanceOf(SprintReviewPermissionDeniedException.class);
    assertThat(review.getSummary()).isEqualTo("1回目");
    assertThat(review.getDemoTargets()).isEmpty();
    verify(sprintReviewRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("準備完了のReviewに不正な準備内容を送ったとき、状態不整合（409）を先に返す（判定順: 409 → 照合の400）")
  void shouldCheckStatusBeforeReconciliation() {
    review.prepare("1回目", List.of(), List.of(), STARTED_AT);
    givenPreparable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(null, List.of(demo("未完成", NOT_DONE_ITEM_ID)), List.of(), false)))
        .isInstanceOf(IllegalStateException.class);
  }

  // ---- 照合（400） ----

  @Test
  @DisplayName("DONEでない項目に理由がないとき、IllegalArgumentExceptionとなり何も保存しない（4a・制約2）")
  void shouldRejectMissingReasonForIncompleteItem() {
    givenPreparable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(null, List.of(demo("検索機能", DONE_ITEM_ID)), List.of(), false)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingPreparedSavedOrPublished();
  }

  @Test
  @DisplayName("未完了の理由が空白のとき、IllegalArgumentExceptionとなり何も保存しない")
  void shouldRejectBlankReason() {
    givenPreparable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        null,
                        List.of(demo("検索機能", DONE_ITEM_ID)),
                        List.of(incomplete(NOT_DONE_ITEM_ID, "  ")),
                        false)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingPreparedSavedOrPublished();
  }

  @Test
  @DisplayName("DONEの項目に未完了の理由を付けたとき、IllegalArgumentExceptionとなる（完了と未完了を混同しない）")
  void shouldRejectReasonForDoneItem() {
    givenPreparable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        null,
                        List.of(demo("検索機能", DONE_ITEM_ID)),
                        List.of(
                            incomplete(NOT_DONE_ITEM_ID, "外部APIの仕様確定待ち"),
                            incomplete(DONE_ITEM_ID, "実は未完了")),
                        false)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingPreparedSavedOrPublished();
  }

  @Test
  @DisplayName("対象Sprintにない項目に未完了の理由を付けたとき、IllegalArgumentExceptionとなる")
  void shouldRejectReasonForUnknownItem() {
    givenPreparable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        null,
                        List.of(demo("検索機能", DONE_ITEM_ID)),
                        List.of(
                            incomplete(NOT_DONE_ITEM_ID, "外部APIの仕様確定待ち"),
                            incomplete(UNKNOWN_ITEM_ID, "対象外")),
                        false)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingPreparedSavedOrPublished();
  }

  @Test
  @DisplayName("同じ項目に未完了の理由を2回付けたとき、IllegalArgumentExceptionとなる")
  void shouldRejectDuplicateIncompleteItem() {
    givenPreparable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        null,
                        List.of(demo("検索機能", DONE_ITEM_ID)),
                        List.of(
                            incomplete(NOT_DONE_ITEM_ID, "理由1"),
                            incomplete(NOT_DONE_ITEM_ID, "理由2")),
                        false)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingPreparedSavedOrPublished();
  }

  @Test
  @DisplayName("DONEでない項目をデモ対象にしたとき、IllegalArgumentExceptionとなる（制約3 DoD未達をインクリメントとして扱わない）")
  void shouldRejectDemoTargetForNotDoneItem() {
    givenPreparable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        null,
                        List.of(demo("未完成の機能", NOT_DONE_ITEM_ID)),
                        List.of(incomplete(NOT_DONE_ITEM_ID, "外部APIの仕様確定待ち")),
                        false)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingPreparedSavedOrPublished();
  }

  @Test
  @DisplayName("対象Sprintにない項目をデモ対象にしたとき、IllegalArgumentExceptionとなる")
  void shouldRejectDemoTargetForUnknownItem() {
    givenPreparable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        null,
                        List.of(demo("他Sprintの機能", UNKNOWN_ITEM_ID)),
                        List.of(incomplete(NOT_DONE_ITEM_ID, "外部APIの仕様確定待ち")),
                        false)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingPreparedSavedOrPublished();
  }

  @Test
  @DisplayName("デモ対象のインクリメント名が重複するとき、IllegalArgumentExceptionとなる（INF-SR-04 の同一性）")
  void shouldRejectDuplicateIncrementName() {
    givenPreparable();
    when(reviewSprintBacklogQuery.findBySprintId(SPRINT_ID))
        .thenReturn(
            List.of(
                new ReviewSprintBacklogItem(DONE_ITEM_ID, true),
                new ReviewSprintBacklogItem(SnowflakeId.of(3003L), true),
                new ReviewSprintBacklogItem(NOT_DONE_ITEM_ID, false)));

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        null,
                        List.of(
                            demo("検索機能", DONE_ITEM_ID), demo("検索機能", SnowflakeId.of(3003L))),
                        List.of(incomplete(NOT_DONE_ITEM_ID, "外部APIの仕様確定待ち")),
                        false)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingPreparedSavedOrPublished();
  }

  @Test
  @DisplayName("同じ項目を2つのデモ対象にしたとき、IllegalArgumentExceptionとなる")
  void shouldRejectDuplicateDemoTargetItem() {
    givenPreparable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        null,
                        List.of(demo("検索機能", DONE_ITEM_ID), demo("検索機能（再掲）", DONE_ITEM_ID)),
                        List.of(incomplete(NOT_DONE_ITEM_ID, "外部APIの仕様確定待ち")),
                        false)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingPreparedSavedOrPublished();
  }

  @Test
  @DisplayName("デモ対象がなく、ユーザーの確認もないとき、デモ対象がないことを通知して何も保存しない（代替フロー5a）")
  void shouldNotifyWhenNoDemoTargetWithoutConfirmation() {
    givenPreparable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        null,
                        List.of(),
                        List.of(incomplete(NOT_DONE_ITEM_ID, "外部APIの仕様確定待ち")),
                        false)))
        .isInstanceOfSatisfying(
            IllegalArgumentException.class,
            e -> assertThat(e.getMessage()).containsIgnoringCase("demo"));
    assertNothingPreparedSavedOrPublished();
  }
}
