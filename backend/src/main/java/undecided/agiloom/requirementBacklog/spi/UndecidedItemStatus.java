package undecided.agiloom.requirementBacklog.spi;

/**
 * 未決定事項の状態を表す区分値（INF-BL-25、ST-BL-24〜26）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。
 *
 * <ul>
 *   <li>{@link #UNDECIDED}: 未決定（初期状態）
 *   <li>{@link #DECIDED}: 決定済み
 *   <li>{@link #REJECTED}: 却下
 * </ul>
 *
 * <p>許可される遷移（COND-BL-10）：未決定 → 決定済み、未決定 → 却下 のみ。
 */
public enum UndecidedItemStatus {
  UNDECIDED("未決定"),
  DECIDED("決定済み"),
  REJECTED("却下");

  private final String label;

  UndecidedItemStatus(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
