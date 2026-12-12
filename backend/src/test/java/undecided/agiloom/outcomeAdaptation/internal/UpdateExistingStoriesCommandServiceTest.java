package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.outcomeAdaptation.spi.ExistingStoryChange;
import undecided.agiloom.outcomeAdaptation.spi.ExistingStoryUpdated;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItemType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("既存Story更新コマンドサービスの単体テスト（UC-SR-011）")
class UpdateExistingStoriesCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  // Sprint ID と取り違えたことを検出できるよう、チーム ID は別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId STAKEHOLDER_ID = SnowflakeId.of(8501L);
  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId OTHER_REVIEW_ID = SnowflakeId.of(7002L);
  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(9501L);
  private static final SnowflakeId OTHER_REVIEW_FEEDBACK = SnowflakeId.of(9601L);
  private static final SnowflakeId MISSING_FEEDBACK = SnowflakeId.of(9999L);
  private static final SnowflakeId CHANGE_ID_1 = SnowflakeId.of(9801L);
  private static final SnowflakeId CHANGE_ID_2 = SnowflakeId.of(9802L);
  private static final SnowflakeId CHANGE_ID_3 = SnowflakeId.of(9803L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime STARTED_AT = LocalDateTime.of(2026, 12, 10, 9, 30);
  private static final LocalDateTime RECORDED_AT = LocalDateTime.of(2026, 12, 12, 10, 15);
  private static final LocalDateTime DECIDED_AT = LocalDateTime.of(2026, 12, 12, 16, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 13, 15, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  private static final ReviewFeedbackRelatedItem STORY_3001 =
      new ReviewFeedbackRelatedItem(ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(3001L));
  private static final ReviewFeedbackRelatedItem FEATURE_4001 =
      new ReviewFeedbackRelatedItem(ReviewFeedbackRelatedItemType.FEATURE, SnowflakeId.of(4001L));
  private static final ReviewFeedbackRelatedItem EPIC_5001 =
      new ReviewFeedbackRelatedItem(ReviewFeedbackRelatedItemType.EPIC, SnowflakeId.of(5001L));
  private static final String CONTENT_1 = "受入条件に「関連度の高い順に並ぶ」を追加する";
  private static final String CONTENT_2 = "検索条件の保存を Feature の範囲に含める";
  private static final String CONTENT_3 = "Epic の説明に検索体験の改善を追記する";

  @Mock private SprintReviewRepository sprintReviewRepository;
  @Mock private ReviewFeedbackRepository reviewFeedbackRepository;
  @Mock private ReviewFeedbackDispositionRepository reviewFeedbackDispositionRepository;
  @Mock private ExistingStoryChangeRepository existingStoryChangeRepository;
  @Mock private ReviewTargetSprintQuery reviewTargetSprintQuery;
  @Mock private ScrumTeamRoleCheck scrumTeamRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateExistingStoriesCommandService service;
  /** リポジトリに保存済みのフィードバック（ID → フィードバック）。 */
  private final Map<SnowflakeId, ReviewFeedback> feedbacks = new HashMap<>();
  /** リポジトリに保存済みの対応方針（フィードバック ID → 対応方針）。 */
  private final Map<SnowflakeId, ReviewFeedbackDisposition> dispositions = new HashMap<>();
  /** リポジトリに保存した変更記録（保存した順）。 */
  private final List<ExistingStoryChange> savedChanges = new ArrayList<>();

  @BeforeEach
  void setUp() {
    service =
        new UpdateExistingStoriesCommandService(
            sprintReviewRepository,
            reviewFeedbackRepository,
            reviewFeedbackDispositionRepository,
            existingStoryChangeRepository,
            reviewTargetSprintQuery,
            scrumTeamRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
    storeFeedback(FEEDBACK_ID, REVIEW_ID);
    storeFeedback(OTHER_REVIEW_FEEDBACK, OTHER_REVIEW_ID);
    // 取得方法と保存方法（save か saveAll か）は実装に任せるため、CrudRepository の契約どおりに振る舞う
    // テストダブルを lenient に用意する
    lenient()
        .when(reviewFeedbackRepository.findById(any()))
        .thenAnswer(i -> Optional.ofNullable(feedbacks.get(i.<SnowflakeId>getArgument(0))));
    lenient()
        .when(reviewFeedbackDispositionRepository.findByFeedbackId(any()))
        .thenAnswer(i -> Optional.ofNullable(dispositions.get(i.<SnowflakeId>getArgument(0))));
    lenient()
        .when(existingStoryChangeRepository.save(any(ExistingStoryChange.class)))
        .thenAnswer(
            i -> {
              ExistingStoryChange change = i.getArgument(0);
              savedChanges.add(change);
              return change;
            });
    lenient()
        .when(existingStoryChangeRepository.saveAll(anyIterable()))
        .thenAnswer(
            i -> {
              List<ExistingStoryChange> changes = new ArrayList<>();
              i.<Iterable<ExistingStoryChange>>getArgument(0).forEach(changes::add);
              savedChanges.addAll(changes);
              return changes;
            });
    lenient()
        .when(snowflakeIdGenerator.nextIdValue())
        .thenReturn(CHANGE_ID_1, CHANGE_ID_2, CHANGE_ID_3);
  }

  private void storeFeedback(SnowflakeId feedbackId, SnowflakeId sprintReviewId) {
    feedbacks.put(
        feedbackId,
        ReviewFeedback.record(
            feedbackId,
            sprintReviewId,
            "検索結果の並び順を関連度順にしてほしい",
            "顧客 花子",
            null,
            List.of(),
            List.of(),
            STAKEHOLDER_ID,
            RECORDED_AT));
  }

  /** フィードバックの対応方針を決定済みにしておく。 */
  private void givenDisposition(SnowflakeId feedbackId, ReviewFeedbackDispositionType type) {
    boolean needInfo = type == ReviewFeedbackDispositionType.NEED_INFO;
    dispositions.put(
        feedbackId,
        ReviewFeedbackDisposition.decide(
            SnowflakeId.of(9701L),
            feedbackId,
            type,
            "既存の Story の受入条件を見直すため",
            needInfo ? "顧客 花子" : null,
            needInfo ? "利用場面" : null,
            PO_ID,
            DECIDED_AT));
  }

  private static UpdateExistingStoriesCommand command(
      SnowflakeId actorId, SnowflakeId feedbackId, List<UpdateExistingStoriesCommand.Change> changes) {
    return new UpdateExistingStoriesCommand(SPRINT_ID, feedbackId, actorId, changes);
  }

  private static UpdateExistingStoriesCommand.Change change(
      ReviewFeedbackRelatedItem item, String content) {
    return new UpdateExistingStoriesCommand.Change(item, content);
  }

  private static UpdateExistingStoriesCommand singleChange(SnowflakeId actorId) {
    return command(actorId, FEEDBACK_ID, List.of(change(STORY_3001, CONTENT_1)));
  }

  private void givenReview() {
    SprintReview review =
        SprintReview.start(REVIEW_ID, SPRINT_ID, LocalDate.of(2026, 12, 10), STARTED_AT);
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));
  }

  private void givenTarget() {
    when(reviewTargetSprintQuery.findById(SPRINT_ID))
        .thenReturn(Optional.of(new ReviewTargetSprint(SPRINT_ID, SCRUM_TEAM_ID, true)));
  }

  private void givenActorIsProductOwner(SnowflakeId actorId, boolean productOwner) {
    when(scrumTeamRoleCheck.isProductOwner(SCRUM_TEAM_ID, actorId)).thenReturn(productOwner);
  }

  /** 対象の存在・権限・対応方針（MODIFY_STORY）を満たし、入力だけが結果を決める状態。 */
  private void givenUpdatable() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(PO_ID, true);
    givenDisposition(FEEDBACK_ID, ReviewFeedbackDispositionType.MODIFY_STORY);
  }

  private void assertNothingSavedOrPublished() {
    assertThat(savedChanges).isEmpty();
    verify(existingStoryChangeRepository, never()).save(any());
    verify(existingStoryChangeRepository, never()).saveAll(anyIterable());
    verifyNoInteractions(eventPublisher);
  }

  /** 指定した対象項目について保存した変更記録の ID を返す。 */
  private SnowflakeId idOf(ReviewFeedbackRelatedItem item) {
    List<SnowflakeId> ids =
        savedChanges.stream()
            .filter(saved -> saved.getItem().equals(item))
            .map(ExistingStoryChange::getId)
            .toList();
    assertThat(ids).as("%s の変更記録が 1 件保存されている", item).hasSize(1);
    return ids.get(0);
  }

  private List<ExistingStoryUpdated> publishedEvents(int count) {
    ArgumentCaptor<ExistingStoryUpdated> captor = ArgumentCaptor.forClass(ExistingStoryUpdated.class);
    verify(eventPublisher, times(count)).publishEvent(captor.capture());
    return captor.getAllValues();
  }

  // ---- 正常系 ----

  @Test
  @DisplayName("POがMODIFY_STORYのフィードバックに既存Storyの変更を送ったとき、新しいIDで根拠のフィードバックID・対象項目・変更内容・変更者・Clockの現在時刻を保存し、そのIDを返す（基本フロー3〜8）")
  void shouldRecordChange() {
    givenUpdatable();

    List<SnowflakeId> ids = service.execute(singleChange(PO_ID));

    assertThat(ids).containsExactly(CHANGE_ID_1);
    assertThat(savedChanges).hasSize(1);
    ExistingStoryChange saved = savedChanges.get(0);
    assertThat(saved.getId()).isEqualTo(CHANGE_ID_1);
    assertThat(saved.getFeedbackId()).isEqualTo(FEEDBACK_ID);
    assertThat(saved.getItem()).isEqualTo(STORY_3001);
    assertThat(saved.getChangeContent()).isEqualTo(CONTENT_1);
    assertThat(saved.getChangedBy()).isEqualTo(PO_ID);
    assertThat(saved.getChangedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("Story・Feature・Epicの複数の変更を送ったとき、項目ごとの変更内容で全件を保存し、IDを指定した順で返す（代替フロー3a 一括更新、制約1）")
  void shouldRecordEveryChangeInOrder() {
    givenUpdatable();

    List<SnowflakeId> ids =
        service.execute(
            command(
                PO_ID,
                FEEDBACK_ID,
                List.of(
                    change(STORY_3001, CONTENT_1),
                    change(FEATURE_4001, CONTENT_2),
                    change(EPIC_5001, CONTENT_3))));

    assertThat(savedChanges)
        .extracting(ExistingStoryChange::getItem, ExistingStoryChange::getChangeContent)
        .containsExactlyInAnyOrder(
            tuple(STORY_3001, CONTENT_1), tuple(FEATURE_4001, CONTENT_2), tuple(EPIC_5001, CONTENT_3));
    // 返す ID は、指定した変更の順（Story → Feature → Epic）に、それぞれの記録の ID が並ぶ
    assertThat(ids).containsExactly(idOf(STORY_3001), idOf(FEATURE_4001), idOf(EPIC_5001));
    assertThat(ids).doesNotHaveDuplicates();
    assertThat(savedChanges)
        .allSatisfy(
            saved -> {
              assertThat(saved.getFeedbackId()).isEqualTo(FEEDBACK_ID);
              assertThat(saved.getChangedBy()).isEqualTo(PO_ID);
              assertThat(saved.getChangedAt()).isEqualTo(FIXED_TIME);
            });
  }

  @Test
  @DisplayName("同じIDでも種別が異なる項目は別の対象として受け付ける（重複は種別とIDの組で判定する）")
  void shouldAcceptSameIdWithDifferentType() {
    givenUpdatable();
    ReviewFeedbackRelatedItem feature3001 =
        new ReviewFeedbackRelatedItem(ReviewFeedbackRelatedItemType.FEATURE, SnowflakeId.of(3001L));

    List<SnowflakeId> ids =
        service.execute(
            command(
                PO_ID,
                FEEDBACK_ID,
                List.of(change(STORY_3001, CONTENT_1), change(feature3001, CONTENT_2))));

    assertThat(ids).hasSize(2);
    assertThat(savedChanges)
        .extracting(ExistingStoryChange::getItem)
        .containsExactlyInAnyOrder(STORY_3001, feature3001);
  }

  @Test
  @DisplayName("同じ項目を別の要求で再び変更したとき、前の記録を上書きせず新しいIDの記録を追加する（制約2 変更履歴）")
  void shouldAppendHistoryForRepeatedChange() {
    givenUpdatable();

    service.execute(command(PO_ID, FEEDBACK_ID, List.of(change(STORY_3001, CONTENT_1))));
    service.execute(command(PO_ID, FEEDBACK_ID, List.of(change(STORY_3001, CONTENT_2))));

    assertThat(savedChanges)
        .extracting(ExistingStoryChange::getId, ExistingStoryChange::getChangeContent)
        .containsExactly(
            tuple(CHANGE_ID_1, CONTENT_1),
            tuple(CHANGE_ID_2, CONTENT_2));
  }

  @Test
  @DisplayName("変更を記録したとき、対象項目ごとにExistingStoryUpdated（EVT-SR-011）を1件ずつ発行し、変更ID・フィードバックID・Review・Sprint・種別・項目ID・変更内容・変更者・変更日時を持つ（後置条件）")
  void shouldPublishEventPerItem() {
    givenUpdatable();

    service.execute(
        command(
            PO_ID,
            FEEDBACK_ID,
            List.of(change(STORY_3001, CONTENT_1), change(FEATURE_4001, CONTENT_2))));

    List<ExistingStoryUpdated> events = publishedEvents(2);
    // イベントの変更 ID は、同じ対象項目について保存した記録の ID と一致する
    assertThat(events)
        .extracting(
            ExistingStoryUpdated::changeId,
            ExistingStoryUpdated::itemType,
            ExistingStoryUpdated::itemId,
            ExistingStoryUpdated::changeContent)
        .containsExactlyInAnyOrder(
            tuple(
                idOf(STORY_3001),
                ReviewFeedbackRelatedItemType.STORY,
                SnowflakeId.of(3001L),
                CONTENT_1),
            tuple(
                idOf(FEATURE_4001),
                ReviewFeedbackRelatedItemType.FEATURE,
                SnowflakeId.of(4001L),
                CONTENT_2));
    assertThat(events)
        .allSatisfy(
            event -> {
              assertThat(event.feedbackId()).isEqualTo(FEEDBACK_ID);
              assertThat(event.sprintReviewId()).isEqualTo(REVIEW_ID);
              assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
              assertThat(event.changedBy()).isEqualTo(PO_ID);
              assertThat(event.changedAt()).isEqualTo(FIXED_TIME);
            });
  }

  @Test
  @DisplayName("変更を記録しても、対応方針とフィードバックは保存し直さない（読むだけで、他の記録を変更しない）")
  void shouldNotModifyDispositionOrFeedback() {
    givenUpdatable();

    service.execute(singleChange(PO_ID));

    verify(reviewFeedbackDispositionRepository, never()).save(any());
    verify(reviewFeedbackDispositionRepository, never()).saveAndFlush(any());
    verify(reviewFeedbackRepository, never()).save(any());
    assertThat(dispositions.get(FEEDBACK_ID).getDisposition())
        .isEqualTo(ReviewFeedbackDispositionType.MODIFY_STORY);
    assertThat(dispositions.get(FEEDBACK_ID).getUpdatedAt()).isNull();
  }

  // ---- 409（対応方針が MODIFY_STORY でない） ----

  @Test
  @DisplayName("対応方針が未決定のフィードバックのとき、IllegalStateExceptionとなり何も保存・発行しない（前置条件2）")
  void shouldRejectUndecidedFeedback() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(PO_ID, true);

    assertThatThrownBy(() -> service.execute(singleChange(PO_ID)))
        .isInstanceOf(IllegalStateException.class);
    assertNothingSavedOrPublished();
  }

  @ParameterizedTest(name = "対応方針が {0} なら拒否する")
  @EnumSource(
      value = ReviewFeedbackDispositionType.class,
      names = "MODIFY_STORY",
      mode = EnumSource.Mode.EXCLUDE)
  @DisplayName("対応方針がMODIFY_STORY以外のとき、IllegalStateExceptionとなり何も保存・発行しない（前置条件2）")
  void shouldRejectOtherDisposition(ReviewFeedbackDispositionType type) {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(PO_ID, true);
    givenDisposition(FEEDBACK_ID, type);

    assertThatThrownBy(() -> service.execute(singleChange(PO_ID)))
        .isInstanceOf(IllegalStateException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 400（入力） ----

  @Test
  @DisplayName("変更が1件もないとき、IllegalArgumentExceptionとなり何も保存・発行しない")
  void shouldRejectEmptyChanges() {
    givenUpdatable();

    assertThatThrownBy(() -> service.execute(command(PO_ID, FEEDBACK_ID, List.of())))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("同じ種別とIDの項目を重ねて指定したとき、IllegalArgumentExceptionとなり何も保存・発行しない")
  void shouldRejectDuplicateItems() {
    givenUpdatable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        PO_ID,
                        FEEDBACK_ID,
                        List.of(change(STORY_3001, CONTENT_1), change(STORY_3001, CONTENT_2)))))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("一括更新の一部の変更内容が空白のとき、IllegalArgumentExceptionとなり、他の項目も含めて何も保存・発行しない")
  void shouldRejectBlankContentWithoutPartialSave() {
    givenUpdatable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(
                        PO_ID,
                        FEEDBACK_ID,
                        List.of(change(STORY_3001, CONTENT_1), change(FEATURE_4001, " ")))))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 404（対象の存在） ----

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenReviewNotStarted() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(singleChange(PO_ID)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("対象Sprintが存在しない（論理削除済みを含む）とき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenSprintMissing() {
    givenReview();
    when(reviewTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(singleChange(PO_ID)))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("指定したフィードバックが存在しないとき、EntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenFeedbackMissing() {
    givenUpdatable();

    assertThatThrownBy(
            () ->
                service.execute(
                    command(PO_ID, MISSING_FEEDBACK, List.of(change(STORY_3001, CONTENT_1)))))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("別のSprint Reviewのフィードバックを指定したとき、対応方針がMODIFY_STORYでもEntityNotFoundExceptionとなり何も保存・発行しない")
  void shouldThrowNotFoundWhenFeedbackBelongsToOtherReview() {
    givenUpdatable();
    givenDisposition(OTHER_REVIEW_FEEDBACK, ReviewFeedbackDispositionType.MODIFY_STORY);

    assertThatThrownBy(
            () ->
                service.execute(
                    command(PO_ID, OTHER_REVIEW_FEEDBACK, List.of(change(STORY_3001, CONTENT_1)))))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 403（PO のみ、制約3） ----

  @Test
  @DisplayName("操作者がチームのSMのとき、PO/SMの判定では許可される従業員でも権限エラーとなり何も保存・発行しない（制約3 POのみ）")
  void shouldRejectScrumMaster() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(SM_ID, false);
    givenDisposition(FEEDBACK_ID, ReviewFeedbackDispositionType.MODIFY_STORY);
    // PO/SM 判定やメンバー判定を流用する誤った実装を通さないよう、それらの判定では許可される状態にする
    lenient()
        .when(scrumTeamRoleCheck.isProductOwnerOrScrumMaster(SCRUM_TEAM_ID, SM_ID))
        .thenReturn(true);
    lenient().when(scrumTeamRoleCheck.isTeamMember(SCRUM_TEAM_ID, SM_ID)).thenReturn(true);

    assertThatThrownBy(() -> service.execute(singleChange(SM_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者がチームの開発者のとき、権限エラーとなり何も保存・発行しない")
  void shouldRejectDeveloper() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(DEVELOPER_ID, false);
    givenDisposition(FEEDBACK_ID, ReviewFeedbackDispositionType.MODIFY_STORY);
    lenient().when(scrumTeamRoleCheck.isTeamMember(SCRUM_TEAM_ID, DEVELOPER_ID)).thenReturn(true);

    assertThatThrownBy(() -> service.execute(singleChange(DEVELOPER_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("ステークホルダー（チーム外）の従業員のとき、権限エラーとなり何も保存・発行しない")
  void shouldRejectStakeholder() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(STAKEHOLDER_ID, false);
    givenDisposition(FEEDBACK_ID, ReviewFeedbackDispositionType.MODIFY_STORY);

    assertThatThrownBy(() -> service.execute(singleChange(STAKEHOLDER_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("POでない操作者が存在しないフィードバックを指定したとき、権限エラーを先に返す（判定順: 403 → フィードバックの404）")
  void shouldCheckPermissionBeforeFeedbackExistence() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(DEVELOPER_ID, false);

    assertThatThrownBy(
            () ->
                service.execute(
                    command(DEVELOPER_ID, MISSING_FEEDBACK, List.of(change(STORY_3001, CONTENT_1)))))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("POでない操作者が対応方針の未決定のフィードバックを指定したとき、権限エラーを先に返す（判定順: 403 → 対応方針の409）")
  void shouldCheckPermissionBeforeDisposition() {
    givenReview();
    givenTarget();
    givenActorIsProductOwner(DEVELOPER_ID, false);

    assertThatThrownBy(() -> service.execute(singleChange(DEVELOPER_ID)))
        .isInstanceOf(SprintReviewPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }
}
