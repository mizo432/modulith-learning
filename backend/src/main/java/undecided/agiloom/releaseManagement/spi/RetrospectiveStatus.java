package undecided.agiloom.releaseManagement.spi;

/**
 * レトロスペクティブの状態を表す区分値（INF-AD-08 状態）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。初期状態は記録済で（INF-AD-08 状態遷移で記録済の遷移元は「-」、トリガーは
 * UC-AD-017、docs/plans/issue-790-plan.md R3）、完了へ遷移する。
 */
public enum RetrospectiveStatus {
  RECORDED("記録済"),
  COMPLETED("完了");

  private final String label;

  RetrospectiveStatus(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
