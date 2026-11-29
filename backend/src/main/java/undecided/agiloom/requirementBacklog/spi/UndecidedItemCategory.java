package undecided.agiloom.requirementBacklog.spi;

/**
 * 未決定事項のカテゴリを表す区分値（VAR-BL-05）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum UndecidedItemCategory {
  FUNCTION("機能"),
  DESIGN("設計"),
  IMPLEMENTATION("実装"),
  TEST("テスト"),
  OTHER("その他");

  private final String label;

  UndecidedItemCategory(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
