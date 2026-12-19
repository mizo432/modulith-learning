package undecided.agiloom.qualityVerification.internal;

/**
 * 品質検証の操作に必要な役割を持たない場合にスローされる例外。プレゼンテーション層で HTTP 403 に変換する。
 *
 * <ul>
 *   <li>Definition of Done の定義・更新（UC-QL-001・UC-QL-002 関連アクター ACT-03・ACT-04）: 対象チームの SM と開発者のみ
 * </ul>
 */
class QualityVerificationPermissionDeniedException extends RuntimeException {

  QualityVerificationPermissionDeniedException(String message) {
    super(message);
  }
}
