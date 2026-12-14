package undecided.agiloom.releaseManagement.spi;

/**
 * 利用状況の状態を表す区分値（INF-AD-04 状態遷移）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum UsageStatus {
  MEASURING("測定中"),
  COMPLETED("完了");

  private final String label;

  UsageStatus(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
