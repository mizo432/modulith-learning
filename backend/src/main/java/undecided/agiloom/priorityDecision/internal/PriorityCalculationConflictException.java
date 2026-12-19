package undecided.agiloom.priorityDecision.internal;

/**
 * 優先順位の計算結果の保存が、同じ優先順位スコアの同時の更新と競合した場合にスローされる例外。プレゼンテーション層で HTTP 409
 * （w.ag.pr.2011）に変換する（docs/plans/issue-1023-plan.md D9）。
 *
 * <p>評価基準の競合（2003・2005）、価値の評価の競合（2006）、Kano 分類の競合（2007）、リスク評価の競合（2008）、コスト見積りの競合
 * （2009）と区別するため、サービスでこの例外に変換する。メッセージに DB・ORM のメッセージは含めない。
 */
class PriorityCalculationConflictException extends RuntimeException {

  PriorityCalculationConflictException(String message, Throwable cause) {
    super(message, cause);
  }
}
