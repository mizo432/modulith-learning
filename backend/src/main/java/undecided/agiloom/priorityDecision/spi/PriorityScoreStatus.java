package undecided.agiloom.priorityDecision.spi;

/**
 * 優先順位スコアの状態を表す区分値（INF-PR-02 状態遷移、BUC-PR-02 関連状態）。
 *
 * <p>UC-PR-004 が起こすのは「未評価 → 評価中」だけで、未評価はスコアがないことで表す（docs/plans/issue-1019-plan.md M5）。評価済み
 * への遷移は後続の UC で加える。DBにはコード値のみを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum PriorityScoreStatus {
  EVALUATING("評価中");

  private final String label;

  PriorityScoreStatus(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
