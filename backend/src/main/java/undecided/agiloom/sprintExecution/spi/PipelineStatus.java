package undecided.agiloom.sprintExecution.spi;

/**
 * ES-04（CI/CD パイプライン）のビルド・デプロイの状況（UC-SP-019、EVT-SP-015、SCR-015 のビルド状況）。
 *
 * <p>ビルドとデプロイで同じ値を使う（Issue #1076 計画）。
 */
public enum PipelineStatus {
  /** 成功。 */
  SUCCESS,
  /** 失敗。 */
  FAILURE,
  /** 実行中。 */
  RUNNING
}
