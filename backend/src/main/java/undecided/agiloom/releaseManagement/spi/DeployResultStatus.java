package undecided.agiloom.releaseManagement.spi;

/**
 * デプロイ結果の状態を表す区分値（INF-AD-03 状態）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum DeployResultStatus {
  DEPLOYING("デプロイ中"),
  SUCCESS("成功"),
  FAILED("失敗"),
  ROLLBACK("ロールバック");

  private final String label;

  DeployResultStatus(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
