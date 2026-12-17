package undecided.agiloom.priorityDecision.spi;

/**
 * リスクレベルを表す区分値（INF-PR-11 リスクレベル、UC-PR-006 リスクを評価する）。
 *
 * <p>リスクレベルは高・中・低から選ぶ（UC-PR-006 制約1）。区分値のため DB にはマスタを作らずコード値だけを保持し、日本語ラベルは
 * アプリ側で対応付ける（ADR-003、docs/plans/issue-1021-plan.md M4・M5）。
 */
public enum RiskLevel {
  HIGH("高"),
  MEDIUM("中"),
  LOW("低");

  private final String label;

  RiskLevel(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
