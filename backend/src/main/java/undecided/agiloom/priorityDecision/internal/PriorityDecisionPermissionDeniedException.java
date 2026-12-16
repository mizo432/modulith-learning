package undecided.agiloom.priorityDecision.internal;

/**
 * 優先順位決定の操作に必要なプロダクトでの役割を持たない場合にスローされる例外。プレゼンテーション層で HTTP 403 に変換する。
 *
 * <ul>
 *   <li>評価基準の定義（UC-PR-001 関連アクター ACT-02）: 対象プロダクトのいずれかのチームの PO のみ
 *   <li>評価基準の更新（UC-PR-002 関連アクター ACT-02）: 対象プロダクトのいずれかのチームの PO のみ
 * </ul>
 */
class PriorityDecisionPermissionDeniedException extends RuntimeException {

  PriorityDecisionPermissionDeniedException(String message) {
    super(message);
  }
}
