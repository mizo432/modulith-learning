package undecided.agiloom.outcomeAdaptation.spi;

/**
 * Review議題の区分（UC-SR-004 制約1）。
 *
 * <p>必須議題（Sprint Goalの確認・成果デモ）は議題名ではなくこの区分で判定する。区分値は処理の分岐条件として使用するものであり、
 * DBにはコード値のみを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum ReviewAgendaType {
  SPRINT_GOAL_CHECK("Sprint Goalの確認"),
  INCREMENT_DEMO("成果デモ"),
  OTHER("その他");

  private final String label;

  ReviewAgendaType(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
