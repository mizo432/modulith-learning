package undecided.agiloom.outcomeAdaptation.spi;

/**
 * フィードバックの対応方針の種類（UC-SR-009 基本フロー6、INF-SR-13 対応方針種類）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003）。
 * EVT-SR-009・SR-04 にある「対応/延期/見送り」は正本でないため持たない。
 */
public enum ReviewFeedbackDispositionType {
  ADD_BACKLOG("バックログに追加"),
  MODIFY_STORY("既存Storyを変更"),
  INVESTIGATE("調査する"),
  HOLD("保留"),
  NO_ACTION("対応しない"),
  /** 追加情報を確認する。確認対象者と確認事項を記録する保留状態（代替フロー6b）。 */
  NEED_INFO("追加情報を確認");

  private final String label;

  ReviewFeedbackDispositionType(String label) {
    this.label = label;
  }

  /** 表示用ラベルを返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
