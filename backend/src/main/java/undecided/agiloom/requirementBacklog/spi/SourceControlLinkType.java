package undecided.agiloom.requirementBacklog.spi;

/** ソース管理情報の種別（UC-BL-025）。コミット／ブランチ／プルリクエストの3種類とする。 */
public enum SourceControlLinkType {
  COMMIT("コミット"),
  BRANCH("ブランチ"),
  PULL_REQUEST("プルリクエスト");

  private final String label;

  SourceControlLinkType(String label) {
    this.label = label;
  }

  /** 表示用の日本語ラベルを返す。 */
  public String label() {
    return label;
  }
}
