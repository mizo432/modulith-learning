package undecided.agiloom.productDiscovery.spi;

/**
 * 実験計画の状態（下書き／実施中／完了）。
 *
 * <p>値集合と初期値（DRAFT）は項目辞書 2.6・物理データモデル（Issue #562）に従います。遷移（下書き→実施中→完了）は
 * ビジネスルール.md の「実験計画の状態遷移」に定義され、UC-DIS-026 で扱います。
 */
public enum ExperimentPlanStatus {
  DRAFT,
  IN_PROGRESS,
  COMPLETED
}
