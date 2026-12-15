package undecided.agiloom.releaseManagement.spi;

/**
 * 仮説検証の状態を表す区分値（INF-AD-06 状態）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。初期状態は検証中で、検証結果が入力されていれば検証完了へ遷移する（INF-AD-06
 * 状態遷移、トリガーは UC-AD-013、docs/plans/issue-786-plan.md H4）。
 */
public enum HypothesisVerificationStatus {
  IN_PROGRESS("検証中"),
  COMPLETED("検証完了");

  private final String label;

  HypothesisVerificationStatus(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
