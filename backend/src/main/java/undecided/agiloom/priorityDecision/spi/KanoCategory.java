package undecided.agiloom.priorityDecision.spi;

/**
 * Kano カテゴリを表す区分値（INF-PR-10 Kanoカテゴリ、UC-PR-005 Kano分類を行う）。
 *
 * <p>要求項目は 5 つのカテゴリから 1 つに分類する（UC-PR-005 制約1）。優先順位の計算の分岐に使う区分値のため、DB にはマスタを作らず
 * コード値だけを保持し、日本語ラベルはアプリ側で対応付ける（ADR-003、docs/plans/issue-1020-plan.md M4・M5）。コード値は項目辞書 2.8
 * の Kano 分類のコード値に合わせる。
 */
public enum KanoCategory {
  MUST_BE("当たり前品質"),
  ONE_DIMENSIONAL("一元品質"),
  ATTRACTIVE("魅力的品質"),
  INDIFFERENT("無関心品質"),
  REVERSE("逆品質");

  private final String label;

  KanoCategory(String label) {
    this.label = label;
  }

  /** 表示用ラベル（日本語）を返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
