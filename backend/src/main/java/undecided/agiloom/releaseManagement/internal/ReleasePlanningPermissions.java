package undecided.agiloom.releaseManagement.internal;

import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリース管理の操作を、操作に必要なプロダクトでの役割を持つ従業員だけに許す。どの役割を求めるかは各メソッドに書き、どの操作に
 * どのメソッドを使うかは呼び出し側のサービスに書く。
 *
 * <p>レトロスペクティブの参照（UC-AD-018）と改善アクションの参照（UC-AD-021）は、関連アクター ACT-01（従業員）〜ACT-05 の全員に
 * 許すため、プロダクトでの役割を求めず、このクラスのメソッドを使わない。{@link ReleasePlanningRoleCheck} が判定できるのは PO・SM・
 * 開発者だけで、役割で判定すると ACT-01・ACT-05 を拒否してしまうためである（docs/plans/issue-791-plan.md X2、
 * docs/plans/issue-794-plan.md V2）。
 */
final class ReleasePlanningPermissions {

  private ReleasePlanningPermissions() {}

  /**
   * 操作者がプロダクトの PO または開発者であることを確かめる。
   *
   * @param operation 拒否メッセージに含める操作名（例: "plan a release"）
   * @throws ReleasePlanPermissionDeniedException PO でも開発者でもない場合
   */
  static void requireProductOwnerOrDeveloper(
      ReleasePlanningRoleCheck roleCheck,
      SnowflakeId productId,
      SnowflakeId actorEmployeeId,
      String operation) {
    if (!roleCheck.isProductOwnerOrDeveloper(productId, actorEmployeeId)) {
      throw denied("the product owner or a developer", productId, operation);
    }
  }

  /**
   * 操作者がプロダクトの開発者であることを確かめる。デプロイの実行（UC-AD-007、BUC-AD-03 制約2）は開発者だけに許し、PO は含めない。
   *
   * @param operation 拒否メッセージに含める操作名（例: "execute a deploy"）
   * @throws ReleasePlanPermissionDeniedException 開発者でない場合
   */
  static void requireDeveloper(
      ReleasePlanningRoleCheck roleCheck,
      SnowflakeId productId,
      SnowflakeId actorEmployeeId,
      String operation) {
    if (!roleCheck.isDeveloper(productId, actorEmployeeId)) {
      throw denied("a developer", productId, operation);
    }
  }

  /**
   * 操作者がプロダクトの PO であることを確かめる。成功指標の定義・更新（UC-AD-010・UC-AD-011、BUC-AD-05 制約2）は PO だけに許し、開発者は含めない。
   *
   * @param operation 拒否メッセージに含める操作名（例: "define a success metric"）
   * @throws ReleasePlanPermissionDeniedException PO でない場合
   */
  static void requireProductOwner(
      ReleasePlanningRoleCheck roleCheck,
      SnowflakeId productId,
      SnowflakeId actorEmployeeId,
      String operation) {
    if (!roleCheck.isProductOwner(productId, actorEmployeeId)) {
      throw denied("the product owner", productId, operation);
    }
  }

  /**
   * 操作者がプロダクトの SM または開発者であることを確かめる。レトロスペクティブの管理（BUC-AD-08）での記録と更新（レトロスペク
   * ティブ UC-AD-017・改善アクションの記録 UC-AD-019・更新 UC-AD-020、関連アクター ACT-03・ACT-04）は SM と開発者だけに許し、PO は
   * 含めない。
   *
   * @param operation 拒否メッセージに含める操作名（例: "record a retrospective"）
   * @throws ReleasePlanPermissionDeniedException SM でも開発者でもない場合
   */
  static void requireScrumMasterOrDeveloper(
      ReleasePlanningRoleCheck roleCheck,
      SnowflakeId productId,
      SnowflakeId actorEmployeeId,
      String operation) {
    if (!roleCheck.isScrumMasterOrDeveloper(productId, actorEmployeeId)) {
      throw denied("the scrum master or a developer", productId, operation);
    }
  }

  /** 拒否の例外を作る。メッセージの書式（"Only {actors} of the product can {operation}: product {id}"）をここに集める。 */
  private static ReleasePlanPermissionDeniedException denied(
      String actors, SnowflakeId productId, String operation) {
    return new ReleasePlanPermissionDeniedException(
        "Only " + actors + " of the product can " + operation + ": product " + productId.value());
  }
}
