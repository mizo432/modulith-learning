package undecided.agiloom.priorityDecision.internal;

import jakarta.persistence.EntityNotFoundException;
import undecided.supporting.snowflake.SnowflakeId;

/** 優先順位決定で対象が存在しない場合の例外（404、RFC 9457）を作る。メッセージの書式をこのクラスに集める。 */
final class NotFoundExceptions {

  private NotFoundExceptions() {}

  /**
   * プロダクトに評価基準が定義されていない場合の例外。評価基準の更新（UC-PR-002 前置条件）と参照（UC-PR-003 代替フロー3a）で、同じ
   * 事実を同じ文言で表す。
   */
  static EntityNotFoundException evaluationCriteriaOf(SnowflakeId productId) {
    return new EntityNotFoundException(
        "Evaluation criteria not found: product " + productId.value());
  }

  /**
   * 操作の対象の要求項目（バックログアイテム）が存在しない場合の例外（要求項目を対象にする操作の前置条件「対象の要求項目が存在する
   * こと」）。
   */
  static EntityNotFoundException backlogItemOf(SnowflakeId backlogItemId) {
    return new EntityNotFoundException("Backlog item not found: " + backlogItemId.value());
  }

  /** 操作の対象のスクラムチームが存在しない場合の例外（優先順位の計算 UC-PR-008、docs/plans/issue-1023-plan.md D2）。 */
  static EntityNotFoundException scrumTeamOf(SnowflakeId scrumTeamId) {
    return new EntityNotFoundException("Scrum team not found: " + scrumTeamId.value());
  }
}
