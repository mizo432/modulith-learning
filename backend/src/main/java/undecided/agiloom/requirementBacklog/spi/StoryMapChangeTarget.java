package undecided.agiloom.requirementBacklog.spi;

/**
 * Story Map変更履歴の対象エンティティ種別（INF-BL-21 の targetEntity）。
 *
 * <p>DBにはコード値（列挙名）のみを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum StoryMapChangeTarget {
  STORY_MAP("Story Map"),
  ACTIVITY("Activity"),
  TASK("Task"),
  STORY("Story"),
  PERSONA("Persona"),
  RELEASE_SLICE("Release Slice"),
  RELEASE_SLICE_STORY("Slice割り当て");

  private final String label;

  StoryMapChangeTarget(String label) {
    this.label = label;
  }

  /** 表示用ラベルを返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
