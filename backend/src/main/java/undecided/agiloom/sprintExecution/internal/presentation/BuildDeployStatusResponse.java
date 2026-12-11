package undecided.agiloom.sprintExecution.internal.presentation;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.internal.query.BuildDeployStatus;
import undecided.agiloom.sprintExecution.spi.PipelineStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ビルド・デプロイ状況のレスポンス（UC-SP-019）。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param sprintId スプリントID
 * @param sprintBacklogItemId Sprint Backlog 項目ID
 * @param buildStatus ビルド状況
 * @param buildUrl ビルド結果の URL。ない場合は null
 * @param deployStatus デプロイ状況。デプロイしていない場合は null
 * @param deployUrl デプロイ結果の URL。ない場合は null
 */
public record BuildDeployStatusResponse(
    String sprintId,
    String sprintBacklogItemId,
    PipelineStatus buildStatus,
    @Nullable String buildUrl,
    @Nullable PipelineStatus deployStatus,
    @Nullable String deployUrl) {

  /** ES-04 から取得した状況と、対象のスプリント・項目の ID から応答を作る。 */
  public static BuildDeployStatusResponse from(
      SnowflakeId sprintId, SnowflakeId sprintBacklogItemId, BuildDeployStatus status) {
    return new BuildDeployStatusResponse(
        text(sprintId),
        text(sprintBacklogItemId),
        status.buildStatus(),
        status.buildUrl(),
        status.deployStatus(),
        status.deployUrl());
  }

  private static String text(SnowflakeId id) {
    return Objects.requireNonNull(id.value()).toString();
  }
}
