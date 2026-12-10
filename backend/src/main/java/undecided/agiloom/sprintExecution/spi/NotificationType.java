package undecided.agiloom.sprintExecution.spi;

/**
 * 通知種類を表す区分値（INF-SP-06、UC-SP-013 制約2）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum NotificationType {
  MENTION("メンション"),
  ASSIGNEE_CHANGE("担当変更"),
  DUE_DATE("期限"),
  AWAITING_DECISION("判断待ち");

  private final String label;

  NotificationType(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
