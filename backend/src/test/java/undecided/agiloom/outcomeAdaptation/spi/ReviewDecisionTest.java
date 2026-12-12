package undecided.agiloom.outcomeAdaptation.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("Review決定事項（INF-SR-08）とReviewアクション（INF-SR-09）エンティティの単体テスト（UC-SR-012）")
class ReviewDecisionTest {

  private static final SnowflakeId DECISION_ID = SnowflakeId.of(9901L);
  private static final SnowflakeId ACTION_ID_1 = SnowflakeId.of(9911L);
  private static final SnowflakeId ACTION_ID_2 = SnowflakeId.of(9912L);
  private static final SnowflakeId REVIEW_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId RECORDED_BY = SnowflakeId.of(8001L);
  private static final LocalDateTime RECORDED_AT = LocalDateTime.of(2026, 12, 12, 11, 0);
  private static final LocalDate DUE_DATE = LocalDate.of(2026, 12, 20);

  private static final String DECISION = "検索結果の並び順は関連度順を既定にする";
  private static final String REASON = "ステークホルダー3名が同じ要望を挙げたため";
  private static final String DISCUSSION = "更新日順を残すかを議論し、切り替えで残すことにした";

  private static ReviewAction action(
      SnowflakeId id, String content, @Nullable String assignee, @Nullable LocalDate dueDate) {
    return ReviewAction.create(id, REVIEW_ID, content, assignee, dueDate, RECORDED_AT);
  }

  private static ReviewDecision record(
      String decision, String reason, @Nullable String discussion, List<ReviewAction> actions) {
    return ReviewDecision.record(
        DECISION_ID, REVIEW_ID, decision, reason, discussion, actions, RECORDED_BY, RECORDED_AT);
  }

  // ---- Review決定事項 ----

  @Test
  @DisplayName("記録したとき、ID・Sprint Review ID・決定事項・決定理由・議論内容・記録者・記録日時を保持する（基本フロー2・3・7、INF-SR-08）")
  void shouldHoldRecordedAttributes() {
    ReviewDecision decision = record(DECISION, REASON, DISCUSSION, List.of());

    assertThat(decision.getId()).isEqualTo(DECISION_ID);
    assertThat(decision.getSprintReviewId()).isEqualTo(REVIEW_ID);
    assertThat(decision.getDecision()).isEqualTo(DECISION);
    assertThat(decision.getReason()).isEqualTo(REASON);
    assertThat(decision.getDiscussion()).isEqualTo(DISCUSSION);
    assertThat(decision.getRecordedBy()).isEqualTo(RECORDED_BY);
    assertThat(decision.getRecordedAt()).isEqualTo(RECORDED_AT);
  }

  @Test
  @DisplayName("議論内容は任意で、省略したときはnullのまま保持する（計画R9）")
  void shouldAllowMissingDiscussion() {
    assertThat(record(DECISION, REASON, null, List.of()).getDiscussion()).isNull();
  }

  @Test
  @DisplayName("継続確認事項がないとき、継続確認事項なし（空）として記録できる（代替フロー4a）")
  void shouldAllowNoActions() {
    assertThat(record(DECISION, REASON, null, List.of()).getActions()).isEmpty();
  }

  @Test
  @DisplayName("継続確認事項を複数指定したとき、指定した順で保持する（基本フロー4）")
  void shouldHoldActionsInGivenOrder() {
    ReviewAction first = action(ACTION_ID_1, "関連度の算出方法を確認する", "鈴木 開発者", DUE_DATE);
    ReviewAction second = action(ACTION_ID_2, "顧客へ結果を共有する", null, null);

    ReviewDecision decision = record(DECISION, REASON, null, List.of(first, second));

    assertThat(decision.getActions())
        .extracting(ReviewAction::getId)
        .containsExactly(ACTION_ID_1, ACTION_ID_2);
  }

  @ParameterizedTest(name = "決定事項「{0}」は拒否する")
  @ValueSource(strings = {"", " ", "　\t"})
  @DisplayName("決定事項が空または空白のとき、IllegalArgumentExceptionとなる（INF-SR-08 #3 必須）")
  void shouldRejectBlankDecision(String decision) {
    assertThatThrownBy(() -> record(decision, REASON, null, List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest(name = "決定理由「{0}」は拒否する")
  @ValueSource(strings = {"", " ", "　\t"})
  @DisplayName("決定理由が空または空白のとき、IllegalArgumentExceptionとなる（制約1 決定事項には決定理由を記録する、INF-SR-08 #4）")
  void shouldRejectBlankReason(String reason) {
    assertThatThrownBy(() -> record(DECISION, reason, null, List.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("決定理由がないとき、記録できない（制約1）")
  void shouldRequireReason() {
    assertThatThrownBy(
            () ->
                ReviewDecision.record(
                    DECISION_ID,
                    REVIEW_ID,
                    DECISION,
                    null,
                    null,
                    List.of(),
                    RECORDED_BY,
                    RECORDED_AT))
        .isInstanceOfAny(NullPointerException.class, IllegalArgumentException.class);
  }

  @Test
  @DisplayName("決定事項・決定理由は上限を設けず、EVT-SR-012・画面の1000文字を超えても記録できる（計画R2）")
  void shouldAcceptLongDecisionAndReason() {
    String longText = "あ".repeat(2001);

    ReviewDecision decision = record(longText, longText, longText, List.of());

    assertThat(decision.getDecision()).isEqualTo(longText);
    assertThat(decision.getReason()).isEqualTo(longText);
    assertThat(decision.getDiscussion()).isEqualTo(longText);
  }

  // ---- Reviewアクション（継続確認事項） ----

  @Test
  @DisplayName("継続確認事項を作成したとき、ID・Sprint Review ID・確認事項・担当者・期限・作成日時を保持する（基本フロー4・5、INF-SR-09）")
  void actionShouldHoldCreatedAttributes() {
    ReviewAction action = action(ACTION_ID_1, "関連度の算出方法を確認する", "鈴木 開発者", DUE_DATE);

    assertThat(action.getId()).isEqualTo(ACTION_ID_1);
    assertThat(action.getSprintReviewId()).isEqualTo(REVIEW_ID);
    assertThat(action.getContent()).isEqualTo("関連度の算出方法を確認する");
    assertThat(action.getAssignee()).isEqualTo("鈴木 開発者");
    assertThat(action.getDueDate()).isEqualTo(DUE_DATE);
    assertThat(action.getCreatedAt()).isEqualTo(RECORDED_AT);
  }

  @Test
  @DisplayName("担当者と期限は任意で、省略したときはnullのまま保持する（基本フロー5「任意」、計画R4）")
  void actionShouldAllowMissingAssigneeAndDueDate() {
    ReviewAction action = action(ACTION_ID_1, "顧客へ結果を共有する", null, null);

    assertThat(action.getAssignee()).isNull();
    assertThat(action.getDueDate()).isNull();
  }

  @ParameterizedTest(name = "確認事項「{0}」は拒否する")
  @ValueSource(strings = {"", " ", "　\t"})
  @DisplayName("継続確認事項の確認事項が空または空白のとき、IllegalArgumentExceptionとなる（INF-SR-09 #3 必須）")
  void actionShouldRejectBlankContent(String content) {
    assertThatThrownBy(() -> action(ACTION_ID_1, content, null, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("担当者が最大文字数（ASSIGNEE_MAX_LENGTH）ちょうどのとき、作成できる（ADR-002）")
  void actionShouldAcceptAssigneeAtMaxLength() {
    String assignee = "a".repeat(ReviewAction.ASSIGNEE_MAX_LENGTH);

    assertThat(action(ACTION_ID_1, "確認する", assignee, null).getAssignee()).isEqualTo(assignee);
  }

  @Test
  @DisplayName("担当者が最大文字数（ASSIGNEE_MAX_LENGTH）を1文字超えるとき、IllegalArgumentExceptionとなる（ADR-002）")
  void actionShouldRejectTooLongAssignee() {
    String assignee = "a".repeat(ReviewAction.ASSIGNEE_MAX_LENGTH + 1);

    assertThatThrownBy(() -> action(ACTION_ID_1, "確認する", assignee, null))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("担当者の最大文字数は、項目辞書の氏名と同じ100文字とする（計画R5）")
  void assigneeMaxLengthShouldBe100() {
    assertThat(ReviewAction.ASSIGNEE_MAX_LENGTH).isEqualTo(100);
  }
}
