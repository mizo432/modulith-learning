package undecided.agiloom.requirementBacklog.spi;

/**
 * Story Map変更履歴の変更タイプ（INF-BL-21）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。VERSION の記録は第4段（#1127）の範囲です。
 */
public enum StoryMapChangeType {
  CREATE("作成"),
  UPDATE("更新"),
  DELETE("削除"),
  REORDER("並べ替え"),
  VERSION("バージョン");

  private final String label;

  StoryMapChangeType(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
