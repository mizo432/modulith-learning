package undecided.agiloom.outcomeAdaptation.spi;

/**
 * Sprint Review の状態を表す区分値（INF-SR-11）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum SprintReviewStatus {
  NOT_PREPARED("未準備"),
  PREPARING("準備中"),
  PREPARED("準備完了"),
  IN_PROGRESS("開催中"),
  COMPLETED("完了");

  private final String label;

  SprintReviewStatus(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
