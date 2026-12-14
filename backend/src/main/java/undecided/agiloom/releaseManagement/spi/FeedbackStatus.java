package undecided.agiloom.releaseManagement.spi;

/**
 * フィードバックの状態を表す区分値（INF-AD-07 状態）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。初期状態は新規で（INF-AD-07 状態遷移で新規の遷移元は「-」、
 * docs/plans/issue-788-plan.md F4）、対応中を経て完了または保留へ遷移する。UC-AD-015 が行うのは新規での登録だけ。
 */
public enum FeedbackStatus {
  NEW("新規"),
  IN_PROGRESS("対応中"),
  COMPLETED("完了"),
  ON_HOLD("保留");

  private final String label;

  FeedbackStatus(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
