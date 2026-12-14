package undecided.agiloom.releaseManagement.internal;

import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;

/** リリース管理の操作を、プロダクトの PO または開発者だけに許す（ACT-02・ACT-04）。 */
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
      throw new ReleasePlanPermissionDeniedException(
          "Only the product owner or a developer of the product can "
              + operation
              + ": product "
              + productId.value());
    }
  }
}
