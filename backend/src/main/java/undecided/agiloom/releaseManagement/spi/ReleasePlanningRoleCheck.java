package undecided.agiloom.releaseManagement.spi;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 従業員が、リリース管理の操作をできるプロダクトでの役割（PO・SM・開発者）を持つかを判定するポート。どの操作にどの役割を求めるかは、
 * 各メソッドの説明と呼び出し側（ReleasePlanningPermissions）に書く。
 *
 * <p>プロダクトとスクラムチームの正は productDiscovery モジュールにある。本モジュールから直接参照せず、
 * 依存を逆転させて実装は productDiscovery 側に置く。
 */
public interface ReleasePlanningRoleCheck {

  /**
   * 従業員が、指定したプロダクトのいずれかのチームの PO または開発者（メンバーで PO でも SM でもない従業員）であるかを返します。
   *
   * @param productId プロダクトの ID
   * @param employeeId 従業員の ID
   * @return PO または開発者であれば true。プロダクトが存在しない（論理削除済みを含む）、またはチームがない場合は false
   */
  boolean isProductOwnerOrDeveloper(SnowflakeId productId, SnowflakeId employeeId);

  /**
   * 従業員が、指定したプロダクトのいずれかのチームの開発者（メンバーで PO でも SM でもない従業員）であるかを返します。デプロイの実行は
   * 開発者だけに許す（BUC-AD-03 制約2）ため、PO は含めません。
   *
   * @param productId プロダクトの ID
   * @param employeeId 従業員の ID
   * @return 開発者であれば true。プロダクトが存在しない（論理削除済みを含む）、またはチームがない場合は false
   */
  boolean isDeveloper(SnowflakeId productId, SnowflakeId employeeId);

  /**
   * 従業員が、指定したプロダクトのいずれかのチームの PO であるかを返します。成功指標の定義は PO だけに許す（BUC-AD-05 制約2）ため、
   * 開発者は含めません。
   *
   * @param productId プロダクトの ID
   * @param employeeId 従業員の ID
   * @return PO であれば true。プロダクトが存在しない（論理削除済みを含む）、またはチームがない場合は false
   */
  boolean isProductOwner(SnowflakeId productId, SnowflakeId employeeId);

  /**
   * 従業員が、指定したプロダクトのいずれかのチームの SM または開発者（メンバーで PO でも SM でもない従業員）であるかを返します。
   * レトロスペクティブの管理（BUC-AD-08）での記録と更新（レトロスペクティブ UC-AD-017・改善アクションの記録 UC-AD-019・更新
   * UC-AD-020）は SM と開発者だけに許す（関連アクター ACT-03・ACT-04）ため、PO は含めません。
   *
   * @param productId プロダクトの ID
   * @param employeeId 従業員の ID
   * @return SM または開発者であれば true。プロダクトが存在しない（論理削除済みを含む）、またはチームがない場合は false
   */
  boolean isScrumMasterOrDeveloper(SnowflakeId productId, SnowflakeId employeeId);
}
