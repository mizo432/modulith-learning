package undecided.agiloom.priorityDecision.internal;

/**
 * 同じ要求項目の価値の評価が同時に行われ、保存が競合した場合にスローされる例外。プレゼンテーション層で HTTP 409（w.ag.pr.2006）に
 * 変換する（docs/plans/issue-1019-plan.md D7）。
 *
 * <p>評価基準の競合（OptimisticLockingFailureException・DataIntegrityViolationException → 2005・2003）と区別するため、サービスで
 * この例外に変換する。メッセージに DB・ORM のメッセージは含めない。
 */
class PriorityScoreConflictException extends RuntimeException {

  PriorityScoreConflictException(String message, Throwable cause) {
    super(message, cause);
  }
}
