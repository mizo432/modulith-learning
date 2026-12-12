package undecided.agiloom.outcomeAdaptation.spi;

/**
 * バックログ候補の種類（UC-SR-010 基本フロー3、代替フロー3a・3b、INF-SR-07 #3）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum BacklogCandidateType {
  STORY("Story"),
  FEATURE("Feature"),
  EPIC("Epic");

  private final String label;

  BacklogCandidateType(String label) {
    this.label = label;
  }

  /** 表示用ラベルを返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
