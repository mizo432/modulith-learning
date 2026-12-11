package undecided.agiloom.outcomeAdaptation.spi;

/**
 * Reviewフィードバックの分類（UC-SR-008 制約1、INF-SR-12 フィードバック分類）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum ReviewFeedbackCategory {
  NEW_FEATURE("新機能要望"),
  IMPROVE_FEATURE("既存機能改善"),
  BUG("不具合"),
  RULE_CHANGE("業務ルール変更"),
  UI_UX("UI/UX改善"),
  QUESTION("質問・確認"),
  OTHER("その他");

  private final String label;

  ReviewFeedbackCategory(String label) {
    this.label = label;
  }

  /** 表示用ラベルを返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
