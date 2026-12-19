package undecided.agiloom.priorityDecision.spi;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 従業員が、優先順位決定の操作に必要な役割を持つかを判定するポート。どの単位（プロダクト・スクラムチーム）でどの役割を判定するか
 * と、そのメソッドを使う操作は、各メソッドに書く。
 *
 * <p>プロダクトとスクラムチームの正は productDiscovery モジュールにある。本モジュールから直接参照せず、依存を逆転させて実装は
 * productDiscovery 側に置く。
 */
public interface PriorityDecisionRoleCheck {

  /**
   * 従業員が、指定したプロダクトのいずれかのチームの PO であるかを返します。評価基準の定義と更新は PO だけに許す（UC-PR-001・
   * UC-PR-002 関連アクター ACT-02、EVT-PR-001・EVT-PR-002 権限要件）ため、SM と開発者は含めません。
   *
   * @param productId プロダクトの ID
   * @param employeeId 従業員の ID
   * @return PO であれば true。プロダクトが存在しない（論理削除済みを含む）、またはチームがない場合は false
   */
  boolean isProductOwner(SnowflakeId productId, SnowflakeId employeeId);

  /**
   * 従業員が、指定したスクラムチームの PO であるかを返します。要求項目（バックログアイテム）を対象にする操作（価値の評価 UC-PR-004、
   * Kano 分類 UC-PR-005）は、対象の要求項目が属するチームの PO だけに許す（関連アクター ACT-02、EVT-PR-003・EVT-PR-004 権限要件、
   * docs/plans/issue-1019-plan.md D4）ため、SM と開発者は含めません。要求項目はプロダクトではなくチームに属するため、チーム単位で判定します。
   * チームの要求項目の優先順位の計算（UC-PR-008、関連アクター ACT-02）も、そのチームの PO だけに許すためこれで判定します。
   *
   * @param scrumTeamId スクラムチームの ID
   * @param employeeId 従業員の ID
   * @return PO であれば true。チームが存在しない、またはチームのプロダクトが論理削除済みの場合は false
   */
  boolean isProductOwnerOfTeam(SnowflakeId scrumTeamId, SnowflakeId employeeId);

  /**
   * 従業員が、指定したスクラムチームの PO または開発者であるかを返します。リスク評価（UC-PR-006）は、対象の要求項目が属するチームの
   * PO と開発者に許す（関連アクター ACT-02・ACT-04、BUC-PR-02 アクティビティ3、EVT-PR-005 権限要件）ため、SM は含めません。開発者は、
   * メンバーに含まれ PO でも SM でもない従業員とします。
   *
   * @param scrumTeamId スクラムチームの ID
   * @param employeeId 従業員の ID
   * @return PO または開発者であれば true。チームが存在しない、またはチームのプロダクトが論理削除済みの場合は false
   */
  boolean isProductOwnerOrDeveloperOfTeam(SnowflakeId scrumTeamId, SnowflakeId employeeId);

  /**
   * 従業員が、指定したスクラムチームの開発者であるかを返します。コスト見積り（UC-PR-007）は、対象の要求項目が属するチームの開発者
   * だけに許す（関連アクター ACT-04、BUC-PR-02 アクティビティ4、EVT-PR-006 権限要件、docs/plans/issue-1022-plan.md M2）ため、PO と
   * SM は含めません。開発者は、メンバーに含まれ PO でも SM でもない従業員とします。
   *
   * @param scrumTeamId スクラムチームの ID
   * @param employeeId 従業員の ID
   * @return 開発者であれば true。チームが存在しない、またはチームのプロダクトが論理削除済みの場合は false
   */
  boolean isDeveloperOfTeam(SnowflakeId scrumTeamId, SnowflakeId employeeId);
}
