package undecided.agiloom.outcomeAdaptation.spi;

/**
 * Reviewフィードバックに関連付ける対象の種別（UC-SR-007 基本フロー4・制約2）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum ReviewFeedbackRelatedItemType {
  STORY("Story"),
  FEATURE("Feature"),
  EPIC("Epic");

  private final String label;

  ReviewFeedbackRelatedItemType(String label) {
    this.label = label;
  }

  /** 表示用ラベルを返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
