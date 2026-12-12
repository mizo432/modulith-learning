package undecided.agiloom.outcomeAdaptation.internal;

import static undecided.agiloom.outcomeAdaptation.internal.SprintReviewResponse.idString;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAction;
import undecided.agiloom.outcomeAdaptation.spi.ReviewDecision;

/**
 * Review決定事項のレスポンス（UC-SR-012 基本フロー7、INF-SR-08・INF-SR-09）。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param id 決定事項の ID
 * @param sprintReviewId Sprint Review の ID
 * @param decision 決定事項
 * @param reason 決定理由
 * @param discussion 議論内容（省略したときは null）
 * @param actions 継続確認事項（入力した順、なければ空）
 * @param recordedBy 記録した従業員の ID
 * @param recordedAt 記録日時
 */
record ReviewDecisionResponse(
    String id,
    String sprintReviewId,
    String decision,
    String reason,
    @Nullable String discussion,
    List<ActionResponse> actions,
    String recordedBy,
    LocalDateTime recordedAt) {

  static ReviewDecisionResponse from(ReviewDecision decision) {
    return new ReviewDecisionResponse(
        idString(decision.getId()),
        idString(decision.getSprintReviewId()),
        decision.getDecision(),
        decision.getReason(),
        decision.getDiscussion(),
        decision.getActions().stream().map(ActionResponse::from).toList(),
        idString(decision.getRecordedBy()),
        decision.getRecordedAt());
  }

  /**
   * 継続確認事項。
   *
   * @param id Reviewアクションの ID
   * @param content 確認事項
   * @param assignee 担当者の名前（省略したときは null）
   * @param dueDate 期限（省略したときは null）
   */
  record ActionResponse(
      String id, String content, @Nullable String assignee, @Nullable LocalDate dueDate) {

    static ActionResponse from(ReviewAction action) {
      return new ActionResponse(
          idString(action.getId()), action.getContent(), action.getAssignee(), action.getDueDate());
    }
  }
}
