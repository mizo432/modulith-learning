package undecided.agiloom.outcomeAdaptation.internal;

/**
 * Sprint Review を操作する権限がない場合にスローされる例外。プレゼンテーション層で HTTP 403 に変換する。
 *
 * <ul>
 *   <li>開始（UC-SR-001 制約3）: 対象 Sprint のチームの PO または SM のみ
 *   <li>準備（UC-SR-002、SR-02 制約1）: 対象 Sprint のチームの PO・SM・開発者（チームメンバー）のみ
 *   <li>参加者登録（UC-SR-003 関連アクター ACT-02・ACT-03）: 対象 Sprint のチームの PO または SM のみ
 *   <li>議題設定（UC-SR-004 関連アクター ACT-02・ACT-03）: 対象 Sprint のチームの PO または SM のみ
 *   <li>フィードバック記録（UC-SR-007 関連アクター ACT-02・ACT-03・ACT-05）: 対象 Sprint のチームの PO・SM、または Review
 *       参加者に役割 STAKEHOLDER で登録された従業員のみ
 *   <li>デモの記録（UC-SR-006 関連アクター ACT-04）: 対象 Sprint のチームの開発者（PO・SM でないメンバー）のみ
 *   <li>既存Storyの更新（UC-SR-011 制約3）: 対象 Sprint のチームの PO のみ
 *   <li>決定事項の記録（UC-SR-012 関連アクター ACT-02・ACT-03）: 対象 Sprint のチームの PO または SM のみ
 * </ul>
 */
class SprintReviewPermissionDeniedException extends RuntimeException {

  SprintReviewPermissionDeniedException(String message) {
    super(message);
  }
}
