package undecided.agiloom.priorityDecision.spi;

/**
 * 優先順位スコアの状態を表す区分値（INF-PR-02 状態遷移、BUC-PR-02 関連状態）。
 *
 * <p>UC-PR-004 が起こすのは「未評価 → 評価中」で、未評価はスコアがないことで表す（docs/plans/issue-1019-plan.md M5）。UC-PR-008 の
 * 優先順位の計算で「未決定」にする。「評価済み」は状態として持たず、計算の前提（価値・Kano・リスク・コストの評価がそろっていること）
 * で表す（docs/plans/issue-1023-plan.md M4・M5）。DBにはコード値のみを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum PriorityScoreStatus {
  EVALUATING("評価中"),
  UNDECIDED("未決定");

  private final String label;

  PriorityScoreStatus(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
