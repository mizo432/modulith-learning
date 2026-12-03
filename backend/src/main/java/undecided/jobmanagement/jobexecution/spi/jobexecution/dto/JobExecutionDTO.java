package undecided.jobmanagement.jobexecution.spi.jobexecution.dto;

import lombok.Getter;
import lombok.Setter;
import org.jspecify.annotations.Nullable;

@Getter
@Setter
// サービスが setter 経由で値を設定するため、生成直後の未初期化を静的には検証できない
@SuppressWarnings("NullAway")
public class JobExecutionDTO {

  private String id;
  private String executionId;
  private String jobCode;
  private String state;
  private @Nullable String startedAt;
  private @Nullable String completedAt;
  private @Nullable String errorMessage;
  private @Nullable Long processedCount;
  private @Nullable String checkpointPosition;
  private @Nullable String createdBy;
  private @Nullable String actorEmployeeId;
  private @Nullable String parameters;
}
