package undecided.agiloom.priorityDecision.spi;

/**
 * 評価基準の状態を表す区分値（ステート一覧 ST-PR-02 定義済み）。
 *
 * <p>評価基準の状態は未定義（ST-PR-01）と定義済み（ST-PR-02）だけで、未定義は評価基準がないことで表す
 * （docs/plans/issue-1016-plan.md）。DBにはコード値のみを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum EvaluationCriteriaStatus {
  DEFINED("定義済み");

  private final String label;

  EvaluationCriteriaStatus(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
