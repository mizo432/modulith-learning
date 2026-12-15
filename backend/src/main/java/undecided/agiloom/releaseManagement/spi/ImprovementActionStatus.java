package undecided.agiloom.releaseManagement.spi;

/**
 * 改善アクションの状態を表す区分値（INF-AD-09 状態）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。初期状態は未着手で（INF-AD-09 状態遷移で未着手の遷移元は「-」、トリガーは
 * UC-AD-019）、実行中 → 完了 → 効果確認中へ遷移する（docs/plans/issue-792-plan.md R8）。遷移のトリガーは UC-AD-020 で、規則は
 * {@link #canTransitionTo} に書く。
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

  /** 終端状態（効果確認中）かどうかを返します。INF-AD-09 の状態遷移で、効果確認中の遷移先は「-」です。 */
  public boolean isTerminal() {
    return this == EFFECT_VERIFYING;
  }

  /**
   * この状態から指定の状態へ遷移できるかどうかを返します（UC-AD-020 制約2）。INF-AD-09 の状態遷移表にある隣の状態への前進と、
   * 進捗だけを修正するための同じ状態のままの更新を許し（docs/plans/issue-793-plan.md P3）、飛び越しと後戻りは許しません。終端状態
   * からはどの状態へも遷移できません。
   */
  public boolean canTransitionTo(ImprovementActionStatus next) {
    return switch (this) {
      case NOT_STARTED -> next == NOT_STARTED || next == IN_PROGRESS;
      case IN_PROGRESS -> next == IN_PROGRESS || next == COMPLETED;
      case COMPLETED -> next == COMPLETED || next == EFFECT_VERIFYING;
      case EFFECT_VERIFYING -> false;
    };
  }
}
