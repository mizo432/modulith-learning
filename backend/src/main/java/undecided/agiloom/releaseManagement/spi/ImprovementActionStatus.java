package undecided.agiloom.releaseManagement.spi;

/**
 * 改善アクションの状態を表す区分値（INF-AD-09 状態）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。初期状態は未着手で（INF-AD-09 状態遷移で未着手の遷移元は「-」、トリガーは
 * UC-AD-019）、実行中 → 完了 → 効果確認中へ遷移する（docs/plans/issue-792-plan.md R8）。
 */
public enum ImprovementActionStatus {
  NOT_STARTED("未着手"),
  IN_PROGRESS("実行中"),
  COMPLETED("完了"),
  EFFECT_VERIFYING("効果確認中");

  private final String label;

  ImprovementActionStatus(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
