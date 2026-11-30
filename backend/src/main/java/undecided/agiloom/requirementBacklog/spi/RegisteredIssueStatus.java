package undecided.agiloom.requirementBacklog.spi;

/**
 * 課題の状態（VAR-BL-06 課題ステータス）。
 *
 * <p>遷移は未対応→対応中／却下、対応中→未対応／対応済み／却下、対応済み→対応中（再オープン）のみ許可し、
 * 却下は終端状態です。同一状態への更新は、他の項目のみを更新する場合として許可します。
 */
public enum RegisteredIssueStatus {
  OPEN("未対応"),
  IN_PROGRESS("対応中"),
  RESOLVED("対応済み"),
  REJECTED("却下");

  private final String label;

  RegisteredIssueStatus(String label) {
    this.label = label;
  }

  /** 表示名を返します。 */
  public String label() {
    return label;
  }

  /**
   * 指定した状態へ遷移できるかを返します。
   *
   * @param target 遷移先の状態
   * @return 遷移できる場合は true
   */
  public boolean canTransitionTo(RegisteredIssueStatus target) {
    if (this == target) {
      return true;
    }
    return switch (this) {
      case OPEN -> target == IN_PROGRESS || target == REJECTED;
      case IN_PROGRESS -> target == OPEN || target == RESOLVED || target == REJECTED;
      case RESOLVED -> target == IN_PROGRESS;
      case REJECTED -> false;
    };
  }
}
