package undecided.agiloom.productDiscovery.spi;

/**
 * 実験計画の状態（下書き／実施中／完了）。
 *
 * <p>値集合と初期値（DRAFT）は項目辞書 2.6・物理データモデル（Issue #562）に従います。遷移（下書き→実施中→完了）は
 * ビジネスルール.md の「実験計画の状態遷移」に定義され、実施中・完了への遷移はいずれも UC-DIS-026 で扱います。実施中へ遷移させる
 * 独立した UC は無いため、実験結果の記録（UC-DIS-026）で下書き・実施中から完了へ遷移します。完了は終端状態で、以降の遷移はありません。
 */
public enum ExperimentPlanStatus {
  DRAFT,
  IN_PROGRESS,
  COMPLETED;

  /** 終端状態（完了）かどうかを返します。 */
  public boolean isTerminal() {
    return this == COMPLETED;
  }
}
