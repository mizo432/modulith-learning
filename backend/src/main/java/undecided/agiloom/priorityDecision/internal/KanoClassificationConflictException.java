package undecided.agiloom.priorityDecision.internal;

/**
 * 同じ要求項目の Kano 分類が同時に行われ、保存が競合した場合にスローされる例外。プレゼンテーション層で HTTP 409（w.ag.pr.2007）に
 * 変換する（docs/plans/issue-1020-plan.md D7）。
 *
 * <p>評価基準の競合（OptimisticLockingFailureException・DataIntegrityViolationException → 2005・2003）や価値の評価の競合（2006）と
 * 区別するため、サービスでこの例外に変換する。メッセージに DB・ORM のメッセージは含めない。
 */
class KanoClassificationConflictException extends RuntimeException {

  KanoClassificationConflictException(String message, Throwable cause) {
    super(message, cause);
  }
}
