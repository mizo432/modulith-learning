package undecided.agiloom.sprintExecution.spi;

/**
 * タスク種類（INF-SP-12）。
 *
 * <p>区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum TaskType {
  STORY("Story実現のための開発Task"),
  URGENT("Urgent Task"),
  TECH_DEBT("技術的負債の解消"),
  MAINTENANCE("保守・運用Task"),
  INVESTIGATION("調査Task");

  private final String label;

  TaskType(String label) {
    this.label = label;
  }

  /** 表示用ラベルを返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
