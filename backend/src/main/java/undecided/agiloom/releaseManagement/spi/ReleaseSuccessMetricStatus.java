package undecided.agiloom.releaseManagement.spi;

/**
 * 成功指標の状態を表す区分値（INF-AD-05 状態）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。UC-AD-010 が作るのは初期状態（定義済）だけ。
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

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
