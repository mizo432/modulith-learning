package undecided.agiloom.releaseManagement.spi;

/**
 * リリースノートの状態を表す区分値（INF-AD-02 状態）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum ReleaseNoteStatus {
  DRAFT("ドラフト"),
  PUBLISHED("公開");

  private final String label;

  ReleaseNoteStatus(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
