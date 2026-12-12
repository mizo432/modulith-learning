package undecided.agiloom.outcomeAdaptation.internal;

import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Reviewの決定事項記録コマンド（UC-SR-012）。
 *
 * @param sprintId 対象 Sprint の ID
 * @param actorEmployeeId 記録する従業員の ID（チームの PO・SM であることを検証する）
 * @param decision 決定事項
 * @param reason 決定理由
 * @param discussion 議論内容（任意）
 * @param actions 継続確認事項（なければ空、代替フロー4a）。並び順のまま保存する
 */
record RecordReviewDecisionCommand(
    SnowflakeId sprintId,
    SnowflakeId actorEmployeeId,
    String decision,
    String reason,
    @Nullable String discussion,
    List<Action> actions) {

  RecordReviewDecisionCommand {
    actions = List.copyOf(actions);
  }

  /**
   * 継続確認事項。
   *
   * @param content 確認事項
   * @param assignee 担当者の名前（任意）
   * @param dueDate 期限（任意）
   */
  record Action(String content, @Nullable String assignee, @Nullable LocalDate dueDate) {}
}
