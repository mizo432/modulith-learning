package undecided.agiloom.outcomeAdaptation.spi;

/**
 * インクリメントのデモの成否（UC-SR-006 基本フロー5・代替フロー4a）。
 *
 * <p>失敗（FAILED）のときだけ失敗の理由を記録する。区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum DemoOutcome {
  SUCCEEDED("成功"),
  FAILED("失敗");

  private final String label;

  DemoOutcome(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
