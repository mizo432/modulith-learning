package undecided.agiloom.priorityDecision.spi;

/**
 * コストの単位を表す区分値（UC-PR-007 コストを見積もる）。
 *
 * <p>コストは人日またはストーリーポイントで入力する（UC-PR-007 制約1）。1 つのコスト見積りの実装コストと維持コストに共通の単位とする。
 * 区分値のため DB にはマスタを作らずコード値だけを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003、docs/plans/issue-1022-plan.md
 * M5）。
 */
public enum CostUnit {
  PERSON_DAY("人日"),
  STORY_POINT("ストーリーポイント");

  private final String label;

  CostUnit(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
