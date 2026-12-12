package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAction;
import undecided.agiloom.outcomeAdaptation.spi.ReviewDecision;
import undecided.agiloom.outcomeAdaptation.spi.ExistingStoryChange;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDispositionType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItemType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogItem;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintBacklogQuery;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintGoal;
import undecided.agiloom.outcomeAdaptation.spi.ReviewSprintGoalQuery;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewIncompleteItem;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("SprintReviewQueryServiceの単体テスト（UC-SR-005 Sprint成果を確認する、UC-SR-007 記録したフィードバックの読み直し、UC-SR-011 記録した既存Storyの変更の読み直し）")
class SprintReviewQueryServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId DONE_ITEM_ID = SnowflakeId.of(3001L);
  private static final SnowflakeId TODO_ITEM_ID = SnowflakeId.of(3002L);

  @Mock private SprintReviewRepository sprintReviewRepository;
  @Mock private ReviewSprintGoalQuery reviewSprintGoalQuery;
  @Mock private ReviewSprintBacklogQuery reviewSprintBacklogQuery;
  @Mock private ReviewFeedbackRepository reviewFeedbackRepository;
  @Mock private ReviewFeedbackDispositionRepository reviewFeedbackDispositionRepository;
  @Mock private ExistingStoryChangeRepository existingStoryChangeRepository;
  @Mock private BacklogCandidateRepository backlogCandidateRepository;
  @Mock private ReviewDecisionRepository reviewDecisionRepository;

  private SprintReviewQueryService service;

  @BeforeEach
  void setUp() {
    service =
        new SprintReviewQueryService(
            sprintReviewRepository,
            reviewSprintGoalQuery,
            reviewSprintBacklogQuery,
            reviewFeedbackRepository,
            reviewFeedbackDispositionRepository,
            existingStoryChangeRepository,
            backlogCandidateRepository,
            reviewDecisionRepository);
  }

  private static SprintReview startedReview() {
    return SprintReview.start(
        SnowflakeId.of(7001L),
        SPRINT_ID,
        LocalDate.of(2026, 12, 10),
        LocalDateTime.of(2026, 12, 10, 9, 30));
  }

  private static SprintReview preparedReview() {
    SprintReview review = startedReview();
    review.prepare(
        null,
        List.of(),
        List.of(
            SprintReviewIncompleteItem.create(
                SnowflakeId.of(9002L), TODO_ITEM_ID, "外部APIの仕様確定待ち")),
        LocalDateTime.of(2026, 12, 11, 15, 0));
    return review;
  }

  @Test
  @DisplayName("Sprint Reviewが未開始のとき、空を返し、Sprint GoalとSprint Backlogは照会しない")
  void shouldReturnEmptyWhenNotStarted() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThat(service.findOutcomeBySprintId(SPRINT_ID)).isEmpty();
    verifyNoInteractions(reviewSprintGoalQuery, reviewSprintBacklogQuery);
  }

  @Test
  @DisplayName("準備中（PREPARING）のとき、IllegalStateExceptionとなり、Sprint GoalとSprint Backlogは照会しない（前置条件 UC-SR-002 完了）")
  void shouldRejectBeforePrepared() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(startedReview()));

    assertThatThrownBy(() -> service.findOutcomeBySprintId(SPRINT_ID))
        .isInstanceOf(IllegalStateException.class);
    verifyNoInteractions(reviewSprintGoalQuery, reviewSprintBacklogQuery);
  }

  @Test
  @DisplayName("準備完了のとき、Sprint Review・照会したSprint Goal・Sprint Backlog項目を成果として返す")
  void shouldReturnOutcomeWithGoalAndBacklog() {
    SprintReview review = preparedReview();
    ReviewSprintGoal goal = new ReviewSprintGoal(SnowflakeId.of(4001L), "検索機能をリリースする");
    List<ReviewSprintBacklogItem> items =
        List.of(
            new ReviewSprintBacklogItem(DONE_ITEM_ID, true),
            new ReviewSprintBacklogItem(TODO_ITEM_ID, false));
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));
    when(reviewSprintGoalQuery.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(goal));
    when(reviewSprintBacklogQuery.findBySprintId(SPRINT_ID)).thenReturn(items);

    Optional<SprintOutcome> result = service.findOutcomeBySprintId(SPRINT_ID);

    assertThat(result)
        .hasValueSatisfying(
            outcome -> {
              assertThat(outcome.review()).isSameAs(review);
              assertThat(outcome.sprintGoal()).isEqualTo(goal);
              assertThat(outcome.backlogItems()).containsExactlyElementsOf(items);
            });
  }

  @Test
  @DisplayName("Sprint Goalが未設定のとき、成果のSprint Goalはnullになる（INF-SR-01 Sprint Goalは任意）")
  void shouldReturnNullGoalWhenNotSet() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(preparedReview()));
    when(reviewSprintGoalQuery.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());
    when(reviewSprintBacklogQuery.findBySprintId(SPRINT_ID)).thenReturn(List.of());

    assertThat(service.findOutcomeBySprintId(SPRINT_ID))
        .hasValueSatisfying(outcome -> assertThat(outcome.sprintGoal()).isNull());
  }

  // ---- UC-SR-007 記録したフィードバックの読み直し ----

  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(9501L);

  @Test
  @DisplayName("記録済みのフィードバックのIDを指定したとき、関連と添付を含むフィードバックを返す")
  void shouldFindFeedbackById() {
    ReviewFeedback feedback =
        ReviewFeedback.record(
            FEEDBACK_ID,
            SnowflakeId.of(7001L),
            "検索結果の並び順を関連度順にしてほしい",
            "顧客 花子",
            null,
            List.of(
                new ReviewFeedbackRelatedItem(
                    ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(3001L))),
            List.of("https://example.com/slides.pdf"),
            SnowflakeId.of(8001L),
            LocalDateTime.of(2026, 12, 12, 10, 15));
    when(reviewFeedbackRepository.findById(FEEDBACK_ID)).thenReturn(Optional.of(feedback));

    Optional<ReviewFeedback> result = service.findFeedbackById(FEEDBACK_ID);

    assertThat(result)
        .hasValueSatisfying(
            found -> {
              assertThat(found.getId()).isEqualTo(FEEDBACK_ID);
              assertThat(found.getRelatedItems())
                  .containsExactly(
                      new ReviewFeedbackRelatedItem(
                          ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(3001L)));
              assertThat(found.getAttachments()).containsExactly("https://example.com/slides.pdf");
            });
  }

  @Test
  @DisplayName("存在しないフィードバックのIDを指定したとき、空を返す")
  void shouldReturnEmptyWhenFeedbackMissing() {
    when(reviewFeedbackRepository.findById(FEEDBACK_ID)).thenReturn(Optional.empty());

    assertThat(service.findFeedbackById(FEEDBACK_ID)).isEmpty();
  }

  // ---- UC-SR-009 未評価（対応方針が未決定）のフィードバック一覧 ----

  private static ReviewFeedback feedback(long id, int minute) {
    return ReviewFeedback.record(
        SnowflakeId.of(id),
        SnowflakeId.of(7001L),
        "要望" + id,
        "顧客 花子",
        null,
        List.of(),
        List.of(),
        SnowflakeId.of(8501L),
        LocalDateTime.of(2026, 12, 12, 10, minute));
  }

  private static ReviewFeedbackDisposition dispositionOf(
      long feedbackId, ReviewFeedbackDispositionType type) {
    return ReviewFeedbackDisposition.decide(
        SnowflakeId.of(feedbackId + 1000L),
        SnowflakeId.of(feedbackId),
        type,
        "判断理由",
        type == ReviewFeedbackDispositionType.NEED_INFO ? "顧客 花子" : null,
        type == ReviewFeedbackDispositionType.NEED_INFO ? "利用場面" : null,
        SnowflakeId.of(8001L),
        LocalDateTime.of(2026, 12, 13, 14, 0));
  }

  @Test
  @DisplayName("未評価一覧は、Reviewのフィードバックのうち対応方針が決定済み（NEED_INFOを含む）のものを除き、リポジトリが返した記録日時の順のまま返す")
  void shouldReturnOnlyUndecidedFeedbacksInRecordedOrder() {
    SprintReview review = startedReview();
    List<ReviewFeedback> feedbacks =
        List.of(feedback(9501L, 0), feedback(9502L, 5), feedback(9503L, 10), feedback(9504L, 15));
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.of(review));
    when(reviewFeedbackRepository.findBySprintReviewIdOrderByRecordedAtAscIdAsc(review.getId()))
        .thenReturn(feedbacks);
    when(reviewFeedbackDispositionRepository.findByFeedbackIdIn(anyCollection()))
        .thenReturn(
            List.of(
                dispositionOf(9502L, ReviewFeedbackDispositionType.HOLD),
                dispositionOf(9504L, ReviewFeedbackDispositionType.NEED_INFO)));

    Optional<List<ReviewFeedback>> result = service.findUndecidedFeedbacksBySprintId(SPRINT_ID);

    assertThat(result)
        .hasValueSatisfying(
            undecided ->
                assertThat(undecided)
                    .extracting(ReviewFeedback::getId)
                    .containsExactly(SnowflakeId.of(9501L), SnowflakeId.of(9503L)));
  }

  @Test
  @DisplayName("Sprint Reviewが開始されていないとき、未評価一覧は空を返し、フィードバックも対応方針も照会しない")
  void undecidedShouldReturnEmptyWhenNotStarted() {
    when(sprintReviewRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThat(service.findUndecidedFeedbacksBySprintId(SPRINT_ID)).isEmpty();
    verifyNoInteractions(reviewFeedbackRepository, reviewFeedbackDispositionRepository);
  }

  // ---- UC-SR-011 記録した既存Storyの変更の読み直し ----

  private static ExistingStoryChange storyChange(long id, long itemId) {
    return ExistingStoryChange.record(
        SnowflakeId.of(id),
        SnowflakeId.of(9501L),
        new ReviewFeedbackRelatedItem(ReviewFeedbackRelatedItemType.STORY, SnowflakeId.of(itemId)),
        "変更内容" + id,
        SnowflakeId.of(8001L),
        LocalDateTime.of(2026, 12, 13, 15, 0));
  }

  /** 取得方法（findById か findAllById か）は実装に任せるため、保存済みの変更だけを返すテストダブルを用意する。 */
  private void givenStoredChanges(ExistingStoryChange... changes) {
    Map<SnowflakeId, ExistingStoryChange> stored = new HashMap<>();
    for (ExistingStoryChange change : changes) {
      stored.put(change.getId(), change);
    }
    lenient()
        .when(existingStoryChangeRepository.findById(any()))
        .thenAnswer(i -> Optional.ofNullable(stored.get(i.<SnowflakeId>getArgument(0))));
    lenient()
        .when(existingStoryChangeRepository.findAllById(anyIterable()))
        .thenAnswer(
            i -> {
              List<ExistingStoryChange> found = new ArrayList<>();
              for (SnowflakeId id : i.<Iterable<SnowflakeId>>getArgument(0)) {
                if (stored.containsKey(id)) {
                  found.add(stored.get(id));
                }
              }
              // findAllById は順序を保証しないため、指定と逆の順で返して並べ直しの有無を区別する
              Collections.reverse(found);
              return found;
            });
  }

  @Test
  @DisplayName("記録した既存Storyの変更を、指定したIDの順で返す（UC-SR-011 基本フロー8・9）")
  void shouldFindStoryChangesInGivenOrder() {
    ExistingStoryChange first = storyChange(9801L, 3001L);
    ExistingStoryChange second = storyChange(9802L, 3002L);
    givenStoredChanges(first, second);

    List<ExistingStoryChange> result =
        service.findStoryChangesByIds(List.of(SnowflakeId.of(9802L), SnowflakeId.of(9801L)));

    assertThat(result).containsExactly(second, first);
  }

  @Test
  @DisplayName("存在しない変更のIDを含むとき、EntityNotFoundExceptionとなる")
  void shouldRejectMissingStoryChange() {
    givenStoredChanges(storyChange(9802L, 3002L));

    assertThatThrownBy(() -> service.findStoryChangesByIds(List.of(SnowflakeId.of(9801L))))
        .isInstanceOf(EntityNotFoundException.class);
  }
  // ---- UC-SR-012 記録した決定事項の読み直し ----

  private static final SnowflakeId DECISION_ID = SnowflakeId.of(9901L);

  @Test
  @DisplayName("記録済みの決定事項のIDを指定したとき、継続確認事項を記録した順で含む決定事項を返す（UC-SR-012）")
  void shouldFindDecisionById() {
    LocalDateTime recordedAt = LocalDateTime.of(2026, 12, 12, 11, 0);
    ReviewDecision decision =
        ReviewDecision.record(
            DECISION_ID,
            SnowflakeId.of(7001L),
            "検索結果の並び順は関連度順を既定にする",
            "ステークホルダー3名が同じ要望を挙げたため",
            null,
            List.of(
                ReviewAction.create(
                    SnowflakeId.of(9911L),
                    SnowflakeId.of(7001L),
                    "関連度の算出方法を確認する",
                    "鈴木 開発者",
                    LocalDate.of(2026, 12, 20),
                    recordedAt),
                ReviewAction.create(
                    SnowflakeId.of(9912L),
                    SnowflakeId.of(7001L),
                    "顧客へ結果を共有する",
                    null,
                    null,
                    recordedAt)),
            SnowflakeId.of(8001L),
            recordedAt);
    when(reviewDecisionRepository.findById(DECISION_ID)).thenReturn(Optional.of(decision));

    Optional<ReviewDecision> result = service.findDecisionById(DECISION_ID);

    assertThat(result)
        .hasValueSatisfying(
            found -> {
              assertThat(found.getId()).isEqualTo(DECISION_ID);
              assertThat(found.getActions())
                  .extracting(ReviewAction::getId)
                  .containsExactly(SnowflakeId.of(9911L), SnowflakeId.of(9912L));
            });
  }

  @Test
  @DisplayName("存在しない決定事項のIDを指定したとき、空を返す（UC-SR-012）")
  void shouldReturnEmptyWhenDecisionMissing() {
    when(reviewDecisionRepository.findById(DECISION_ID)).thenReturn(Optional.empty());

    assertThat(service.findDecisionById(DECISION_ID)).isEmpty();
  }
}
