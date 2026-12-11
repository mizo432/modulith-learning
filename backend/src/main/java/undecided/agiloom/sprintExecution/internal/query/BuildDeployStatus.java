package undecided.agiloom.sprintExecution.internal.query;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.PipelineStatus;

/**
 * ES-04（CI/CD パイプライン）から取得した Sprint Backlog 項目のビルド・デプロイ状況（UC-SP-019）。
 *
 * @param buildStatus ビルド状況
 * @param buildUrl ビルド結果の URL。ない場合は null
 * @param deployStatus デプロイ状況。デプロイしていない場合は null
 * @param deployUrl デプロイ結果の URL。ない場合は null
 */
public record BuildDeployStatus(
    PipelineStatus buildStatus,
    @Nullable String buildUrl,
    @Nullable PipelineStatus deployStatus,
    @Nullable String deployUrl) {}
