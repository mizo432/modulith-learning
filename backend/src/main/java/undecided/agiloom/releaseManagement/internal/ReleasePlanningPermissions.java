package undecided.agiloom.releaseManagement.internal;

import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリース管理の操作を、プロダクトの PO または開発者（ACT-02・ACT-04）、デプロイの実行では開発者（ACT-04）、成功指標の定義・更新
 * では PO（ACT-02）だけに許す。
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

  /** 拒否の例外を作る。メッセージの書式（"Only {actors} of the product can {operation}: product {id}"）をここに集める。 */
  private static ReleasePlanPermissionDeniedException denied(
      String actors, SnowflakeId productId, String operation) {
    return new ReleasePlanPermissionDeniedException(
        "Only " + actors + " of the product can " + operation + ": product " + productId.value());
  }
}
