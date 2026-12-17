package undecided.agiloom.priorityDecision.internal;

/**
 * 同じ要求項目のコスト見積りが同時に行われ、保存が競合した場合にスローされる例外。プレゼンテーション層で HTTP 409（w.ag.pr.2009）に
 * 変換する（docs/plans/issue-1022-plan.md）。
 *
 * <p>評価基準の競合（2003・2005）、価値の評価の競合（2006）、Kano 分類の競合（2007）、リスク評価の競合（2008）と区別するため、
 * サービスでこの例外に変換する。メッセージに DB・ORM のメッセージは含めない。
 */
class CostEstimateConflictException extends RuntimeException {

  CostEstimateConflictException(String message, Throwable cause) {
    super(message, cause);
  }
}
