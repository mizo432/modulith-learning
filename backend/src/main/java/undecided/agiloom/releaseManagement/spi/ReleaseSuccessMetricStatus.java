package undecided.agiloom.releaseManagement.spi;

/**
 * 成功指標の状態を表す区分値（INF-AD-05 状態）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。UC-AD-010 が作るのは初期状態（定義済）だけ。UC-AD-011 の更新は状態を変えない
 * （docs/plans/issue-784-plan.md U1）。
 */
public enum ReleaseSuccessMetricStatus {
  DEFINED("定義済"),
  MEASURING("測定中"),
  ACHIEVED("達成"),
  NOT_ACHIEVED("未達成");

  private final String label;

  ReleaseSuccessMetricStatus(String label) {
    this.label = label;
  }

  /**
   * 終端状態かを返す。INF-AD-05 の状態遷移表で遷移先がない（「-」）のは達成（ACHIEVED）だけで、未達成は測定中へ遷移できるため
   * 終端状態ではない。終端状態の成功指標は更新できない（docs/plans/issue-784-plan.md U2）。
   */
  public boolean isTerminal() {
    return this == ACHIEVED;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
