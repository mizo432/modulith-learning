package undecided.agiloom.priorityDecision.internal;

/**
 * 優先順位決定の操作に必要な役割を持たない場合にスローされる例外。プレゼンテーション層で HTTP 403 に変換する。
 *
 * <ul>
 *   <li>評価基準の定義（UC-PR-001 関連アクター ACT-02）: 対象プロダクトのいずれかのチームの PO のみ
 *   <li>評価基準の更新（UC-PR-002 関連アクター ACT-02）: 対象プロダクトのいずれかのチームの PO のみ
 *   <li>価値の評価（UC-PR-004 関連アクター ACT-02）: 評価する要求項目が属するチームの PO のみ
 *   <li>Kano 分類（UC-PR-005 関連アクター ACT-02）: 分類する要求項目が属するチームの PO のみ
 *   <li>リスク評価（UC-PR-006 関連アクター ACT-02・ACT-04）: 評価する要求項目が属するチームの PO と開発者のみ
 *   <li>コスト見積り（UC-PR-007 関連アクター ACT-04）: 見積もる要求項目が属するチームの開発者のみ
 *   <li>優先順位の計算（UC-PR-008 関連アクター ACT-02）: 計算するチームの PO のみ
 * </ul>
 */
class PriorityDecisionPermissionDeniedException extends RuntimeException {

  PriorityDecisionPermissionDeniedException(String message) {
    super(message);
  }
}
