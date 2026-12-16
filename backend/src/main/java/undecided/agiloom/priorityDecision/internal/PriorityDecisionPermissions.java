package undecided.agiloom.priorityDecision.internal;

import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位決定の操作を、操作に必要なプロダクトでの役割を持つ従業員だけに許す。どの役割を求めるかは各メソッドに書き、どの操作に
 * どのメソッドを使うかは呼び出し側のサービスに書く。
 *
 * <p>評価基準の参照（UC-PR-003）はプロダクトでの役割を求めないため、このクラスを使わない。UC-PR-003 の関連アクターは ACT-01（従業員）・
 * ACT-02（PO）・ACT-05（トラッキング担当）で、制約1「全ユーザーが参照できる」と BUC-PR-01 制約1「評価基準は全関係者が参照できる状態で
 * 管理する」に従う。{@link PriorityDecisionRoleCheck} で判定できるのは PO だけで、PO で判定すると ACT-01・ACT-05 を拒否してしまう
 * （docs/plans/issue-1018-plan.md N2）。
 */
final class PriorityDecisionPermissions {

  private PriorityDecisionPermissions() {}

  /**
   * 操作者がプロダクトの PO であることを確かめる。評価基準の定義と更新（UC-PR-001・UC-PR-002 関連アクター ACT-02、EVT-PR-001・
   * EVT-PR-002 権限要件）は PO だけに許し、SM と開発者は含めない。
   *
   * @param operation 拒否メッセージに含める操作名（例: "define evaluation criteria"）
   * @throws PriorityDecisionPermissionDeniedException PO でない場合
   */
  static void requireProductOwner(
      PriorityDecisionRoleCheck roleCheck,
      SnowflakeId productId,
      SnowflakeId actorEmployeeId,
      String operation) {
    if (!roleCheck.isProductOwner(productId, actorEmployeeId)) {
      throw new PriorityDecisionPermissionDeniedException(
          "Only the product owner of the product can " + operation + ": product " + productId.value());
    }
  }
}
