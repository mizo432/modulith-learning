package undecided.agiloom.qualityVerification.internal;

import undecided.agiloom.qualityVerification.spi.QualityVerificationRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 品質検証の操作を、操作に必要な役割を持つ従業員だけに許す。どの単位でどの役割を求めるかと、そのメソッドを使う操作は各メソッドに書く。
 */
final class QualityVerificationPermissions {

  private QualityVerificationPermissions() {}

  /**
   * 操作者がスクラムチームの SM または開発者であることを確かめる。Definition of Done の定義と更新（UC-QL-001・UC-QL-002 関連アクター
   * ACT-03・ACT-04）が使う。PO は含めない。
   *
   * @param operation 拒否メッセージに含める操作名（例: "define the definition of done"）
   * @throws QualityVerificationPermissionDeniedException SM でも開発者でもない場合（チームが存在しない場合、チームのプロダクトが
   *     論理削除済みの場合を含む）
   */
  static void requireScrumMasterOrDeveloper(
      QualityVerificationRoleCheck roleCheck,
      SnowflakeId scrumTeamId,
      SnowflakeId actorEmployeeId,
      String operation) {
    if (!roleCheck.isScrumMasterOrDeveloperOfTeam(scrumTeamId, actorEmployeeId)) {
      throw new QualityVerificationPermissionDeniedException(
          "Only the scrum master or developers of the team can "
              + operation
              + ": team "
              + scrumTeamId.value());
    }
  }
}
