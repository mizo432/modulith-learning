package undecided.agiloom.outcomeAdaptation.spi;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-SR-012「Reviewの決定事項が記録された」（UC-SR-012 後置条件2）。
 *
 * <p>継続確認事項を次の Sprint Planning や Retrospective から参照できるよう（UC-SR-012 制約2）、継続確認事項を含めて他のモジュールへ
 * 知らせる（モジュール跨ぎはイベント連携のみ）。項目長と必須性の正本は項目辞書と UC-SR-012 本文とし、EVT-SR-012 のイベント属性一覧
 * （決定事項 1000 文字、議論内容 2000 文字）は正本にしない。
 *
 * @param decisionId 決定事項の ID
 * @param sprintReviewId Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param decision 決定事項
 * @param reason 決定理由
 * @param discussion 議論内容（任意）
 * @param actions 継続確認事項（入力した順、なければ空）
 * @param recordedBy 記録した従業員の ID
 * @param recordedAt 記録日時
 */
public record ReviewDecisionRecorded(
    SnowflakeId decisionId,
    SnowflakeId sprintReviewId,
    SnowflakeId sprintId,
    String decision,
    String reason,
    @Nullable String discussion,
    List<Action> actions,
    SnowflakeId recordedBy,
    LocalDateTime recordedAt) {

  public ReviewDecisionRecorded {
    actions = List.copyOf(actions);
  }

  /**
   * 継続確認事項（INF-SR-09）。
   *
   * @param actionId Reviewアクションの ID
   * @param content 確認事項
   * @param assignee 担当者の名前（任意）
   * @param dueDate 期限（任意）
   */
  public record Action(
      SnowflakeId actionId,
      String content,
      @Nullable String assignee,
      @Nullable LocalDate dueDate) {}
}
