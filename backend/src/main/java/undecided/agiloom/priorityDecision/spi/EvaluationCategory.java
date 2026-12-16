package undecided.agiloom.priorityDecision.spi;

/**
 * 評価カテゴリを表す区分値（VAR-PR-02 評価カテゴリ）。
 *
 * <p>評価基準に必須の評価項目の判定（UC-PR-001 制約1）に使う。区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを
 * 保持し、日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum EvaluationCategory {
  VALUE("価値"),
  KANO("Kano"),
  RISK("リスク"),
  COST("コスト");

  private final String label;

  EvaluationCategory(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
