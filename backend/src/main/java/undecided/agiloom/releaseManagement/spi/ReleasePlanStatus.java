package undecided.agiloom.releaseManagement.spi;

/**
 * リリース計画の状態を表す区分値（INF-AD-01 状態、ステートマシン図 Release Plan）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum ReleasePlanStatus {
  PLANNED("計画中"),
  PREPARING("準備中"),
  PREPARED("準備完了"),
  IN_PROGRESS("実施中"),
  COMPLETED("完了");

  private final String label;

  ReleasePlanStatus(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
