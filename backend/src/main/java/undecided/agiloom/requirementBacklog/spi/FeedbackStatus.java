package undecided.agiloom.requirementBacklog.spi;

/**
 * フィードバックの状態（ステート一覧 ST-BL-06〜ST-BL-08）。
 *
 * <p>登録時は「新規」です。「分類済み」「対応済み」への遷移は UC-BL-005（フィードバックを更新する）で扱います。
 */
public enum FeedbackStatus {
  NEW("新規"),
  CLASSIFIED("分類済み"),
  HANDLED("対応済み");

  private final String label;

  FeedbackStatus(String label) {
    this.label = label;
  }

  /** 表示名を返します。 */
  public String label() {
    return label;
  }
}
