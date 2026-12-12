package undecided.agiloom.sprintExecution.spi;

/**
 * Sprint Scope Change の変更種別（UC-SP-024、BUC-SP-06 制約3）。
 *
 * <p>Urgent タスクの Sprint 範囲への追加と削除だけを表す。区分値は処理の分岐条件として使用するものであり、DBにはコード値のみを保持し、
 * 日本語ラベルはアプリ側で対応付ける（ADR-003）。
 */
public enum ScopeChangeType {
  ADD("追加"),
  REMOVE("削除");

  private final String label;

  ScopeChangeType(String label) {
    this.label = label;
  }

  /** 表示用ラベルを返します。DBや分岐条件には使用しません。 */
  public String label() {
    return label;
  }
}
