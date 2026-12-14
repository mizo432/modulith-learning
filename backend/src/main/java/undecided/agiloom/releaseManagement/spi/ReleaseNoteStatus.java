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

  /**
   * 終端状態かを返す。公開（PUBLISHED）はステートマシン図で {@code <<exit>>} であり、終端状態のリリースノートは変更できない
   * （docs/plans/issue-778-plan.md C3）。
   */
  public boolean isTerminal() {
    return this == PUBLISHED;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
