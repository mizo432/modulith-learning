package undecided.agiloom.requirementBacklog.spi;

/**
 * フィードバックの分類（VAR-BL-08）。
 *
 * <p>フィードバックの分類は任意項目です。登録時（UC-BL-004）に指定でき、更新時（UC-BL-005）に変更・クリアできます。
 */
public enum FeedbackCategory {
  FEATURE_REQUEST("機能要望"),
  BUG_REPORT("不具合報告"),
  IMPROVEMENT("改善提案"),
  QUESTION("質問"),
  OTHER("その他");

  private final String label;

  FeedbackCategory(String label) {
    this.label = label;
  }

  /** 表示名を返します。 */
  public String label() {
    return label;
  }
}
