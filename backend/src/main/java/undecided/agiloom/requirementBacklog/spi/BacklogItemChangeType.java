package undecided.agiloom.requirementBacklog.spi;

/** バックログ項目の変更履歴の種別（UC-BL-020）。 */
public enum BacklogItemChangeType {
  STATUS_CHANGE,
  SPRINT_ASSIGNMENT;

  public String label() {
    return switch (this) {
      case STATUS_CHANGE -> "ステータス変更";
      case SPRINT_ASSIGNMENT -> "スプリント割当";
    };
  }
}
