package undecided.agiloom.priorityDecision.internal;

import undecided.agiloom.priorityDecision.spi.PriorityDecisionBacklogItemQuery;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位決定の操作を、操作に必要な役割を持つ従業員だけに許す。どの単位でどの役割を求めるかと、そのメソッドを使う操作は各メソッドに
 * 書く。
 *
 * <p>評価基準の参照（UC-PR-003）はプロダクトでの役割を求めないため、このクラスを使わない。UC-PR-003 の関連アクターは ACT-01（従業員）・
 * ACT-02（PO）・ACT-05（トラッキング担当）で、制約1「全ユーザーが参照できる」と BUC-PR-01 制約1「評価基準は全関係者が参照できる状態で
 * 管理する」に従う。{@link PriorityDecisionRoleCheck} で判定できるのはチームでの役割（PO・開発者）だけで、その役割で判定すると
 * ACT-01・ACT-05 を拒否してしまう（docs/plans/issue-1018-plan.md N2）。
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
      throw denied(
          "Only the product owner of the product can " + operation, "product " + productId.value());
    }
  }

  /**
   * 操作者が、対象の要求項目の所属チームの PO であることを確かめる。要求項目を対象にする操作（価値の評価 UC-PR-004・Kano 分類
   * UC-PR-005、関連アクター ACT-02、EVT-PR-003・EVT-PR-004 権限要件）は PO だけに許し、SM と開発者は含めない。要求項目はチームに
   * 属するため、プロダクトではなくチームで判定する（docs/plans/issue-1019-plan.md D4）。
   *
   * @param operation 拒否メッセージに含める操作名（例: "evaluate value"）
   * @throws PriorityDecisionPermissionDeniedException PO でない場合
   */
  private static void requireProductOwnerOfTeam(
      PriorityDecisionRoleCheck roleCheck,
      SnowflakeId scrumTeamId,
      SnowflakeId actorEmployeeId,
      String operation) {
    if (!roleCheck.isProductOwnerOfTeam(scrumTeamId, actorEmployeeId)) {
      throw denied(
          "Only the product owner of the team can " + operation, "team " + scrumTeamId.value());
    }
  }

  /**
   * 要求項目（バックログアイテム）を対象にする操作で、要求項目があること（404）→ 操作者がその所属チームの PO であること（403）の順に
   * 確かめる。PO の判定に要求項目の所属チームが要るため、この順にする（docs/plans/issue-1019-plan.md D2、issue-1020-plan.md D3）。
   * 価値の評価（UC-PR-004）と Kano 分類（UC-PR-005）が使う。
   *
   * @param operation 拒否メッセージに含める操作名（例: "evaluate value"）
   * @throws jakarta.persistence.EntityNotFoundException 要求項目が存在しない場合
   * @throws PriorityDecisionPermissionDeniedException 所属チームの PO でない場合
   */
  static void requireProductOwnerOfBacklogItemTeam(
      PriorityDecisionRoleCheck roleCheck,
      PriorityDecisionBacklogItemQuery backlogItemQuery,
      SnowflakeId backlogItemId,
      SnowflakeId actorEmployeeId,
      String operation) {
    SnowflakeId scrumTeamId = scrumTeamIdOf(backlogItemQuery, backlogItemId);
    requireProductOwnerOfTeam(roleCheck, scrumTeamId, actorEmployeeId, operation);
  }

  /**
   * 要求項目（バックログアイテム）を対象にする操作で、要求項目があること（404）→ 操作者がその所属チームの PO または開発者であること
   * （403）の順に確かめる。リスク評価（UC-PR-006、関連アクター ACT-02・ACT-04、BUC-PR-02 アクティビティ3、EVT-PR-005 権限要件）が
   * 使う。SM は含めない。
   *
   * @param operation 拒否メッセージに含める操作名（例: "evaluate risk"）
   * @throws jakarta.persistence.EntityNotFoundException 要求項目が存在しない場合
   * @throws PriorityDecisionPermissionDeniedException 所属チームの PO でも開発者でもない場合
   */
  static void requireProductOwnerOrDeveloperOfBacklogItemTeam(
      PriorityDecisionRoleCheck roleCheck,
      PriorityDecisionBacklogItemQuery backlogItemQuery,
      SnowflakeId backlogItemId,
      SnowflakeId actorEmployeeId,
      String operation) {
    SnowflakeId scrumTeamId = scrumTeamIdOf(backlogItemQuery, backlogItemId);
    if (!roleCheck.isProductOwnerOrDeveloperOfTeam(scrumTeamId, actorEmployeeId)) {
      throw denied(
          "Only the product owner or a developer of the team can " + operation,
          "team " + scrumTeamId.value());
    }
  }

  /**
   * 要求項目（バックログアイテム）の所属チームの ID を返す。役割の判定に所属チームが要るため、要求項目を対象にする操作はこれで要求項目
   * があること（404）を先に確かめる。
   *
   * @throws jakarta.persistence.EntityNotFoundException 要求項目が存在しない場合
   */
  private static SnowflakeId scrumTeamIdOf(
      PriorityDecisionBacklogItemQuery backlogItemQuery, SnowflakeId backlogItemId) {
    return backlogItemQuery
        .findScrumTeamId(backlogItemId)
        .orElseThrow(() -> NotFoundExceptions.backlogItemOf(backlogItemId));
  }

  /** 拒否の例外を「理由: 対象」の書式で作る。 */
  private static PriorityDecisionPermissionDeniedException denied(String reason, String target) {
    return new PriorityDecisionPermissionDeniedException(reason + ": " + target);
  }
}
