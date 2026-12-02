package undecided.agiloom.requirementBacklog.spi;

/**
 * Story Mapの状態を表す区分値（INF-BL-13）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。
 *
 * <ul>
 *   <li>{@link #DRAFT}: 下書き。作成直後の状態
 *   <li>{@link #IN_PROGRESS}: 編集中。マップの編集が進んでいる状態
 *   <li>{@link #PUBLISHED}: 公開。公開済みの状態（再編集時のバージョン管理は第4段 #1127）
 * </ul>
 */
public enum StoryMapStatus {
  DRAFT("下書き"),
  IN_PROGRESS("編集中"),
  PUBLISHED("公開");

  private final String label;

  StoryMapStatus(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
