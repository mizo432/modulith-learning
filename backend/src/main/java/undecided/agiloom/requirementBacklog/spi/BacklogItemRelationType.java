package undecided.agiloom.requirementBacklog.spi;

/** 項目関連付けの関連種別（RDRA INF-BL-07、UC-BL-021）。関連種別は 類似／参照／依存 の3種類とする。 */
public enum BacklogItemRelationType {
  SIMILAR("類似"),
  REFERENCE("参照"),
  DEPENDENCY("依存");

  private final String label;

  BacklogItemRelationType(String label) {
    this.label = label;
  }

  /** 表示用の日本語ラベルを返す。 */
  public String label() {
    return label;
  }
}
