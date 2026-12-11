package undecided.agiloom.sprintExecution.spi;

/**
 * Sprint Backlog項目（INF-SP-03）とタスク（INF-SP-10）の作業状態。SCR-015 のカンバンボードの列（未着手／作業中／レビュー中／完了）に対応する。
 *
 * <p>状態遷移は COND-SP-04 に従い、定義された遷移のみ許可する。Sprint Backlog項目（UC-SP-008、Issue #1066 計画）と
 * タスク（UC-SP-021、INF-SP-10 の状態遷移表）は同じ遷移表を共用する。
 */
public enum TaskStatus {
  /** 未着手。 */
  TODO,
  /** 作業中。 */
  IN_PROGRESS,
  /** レビュー中。 */
  IN_REVIEW,
  /** 完了（終端）。 */
  DONE;

  /**
   * 指定した状態へ遷移できるかを返す。
   *
   * <p>未着手→作業中、作業中→レビュー中／完了、レビュー中→完了／作業中（差し戻し）のみ許可する。
   * 同じ状態への遷移・未着手への後戻り・完了からの遷移は許可しない。
   *
   * @param target 遷移先の状態
   * @return 遷移できる場合は true
   */
  public boolean canTransitionTo(TaskStatus target) {
    return switch (this) {
      case TODO -> target == IN_PROGRESS;
      case IN_PROGRESS -> target == IN_REVIEW || target == DONE;
      case IN_REVIEW -> target == DONE || target == IN_PROGRESS;
      case DONE -> false;
    };
  }
}
