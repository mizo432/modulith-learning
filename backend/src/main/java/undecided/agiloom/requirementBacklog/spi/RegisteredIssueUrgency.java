package undecided.agiloom.requirementBacklog.spi;

/**
 * 課題の緊急度（VAR-BL-07 緊急度レベル）。
 *
 * <p>EVT-BL-002「課題が更新された」の属性にある優先度（高・中・低）と同一の値の集合です。
 */
public enum RegisteredIssueUrgency {
  HIGH("高"),
  MEDIUM("中"),
  LOW("低");

  private final String label;

  RegisteredIssueUrgency(String label) {
    this.label = label;
  }

  /** 表示名を返します。 */
  public String label() {
    return label;
  }
}
