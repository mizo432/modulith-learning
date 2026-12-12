package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.ScopeChangeType;
import undecided.agiloom.sprintExecution.spi.SprintScopeChange;

/** Sprint Scope Change のレスポンス（UC-SP-024）。ID は JavaScript の Number 精度対策のため文字列で返す。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SprintScopeChangeResponse {
  private String id;
  private String sprintId;
  private String taskId;
  private ScopeChangeType changeType;
  private @Nullable String reason;
  private String changedBy;
  private LocalDateTime changedAt;

  /** Sprint Scope Change エンティティから応答を作る。 */
  public static SprintScopeChangeResponse from(SprintScopeChange change) {
    return SprintScopeChangeResponse.builder()
        .id(Objects.requireNonNull(change.getId().value()).toString())
        .sprintId(Objects.requireNonNull(change.getSprintId().value()).toString())
        .taskId(Objects.requireNonNull(change.getTaskId().value()).toString())
        .changeType(change.getChangeType())
        .reason(change.getReason())
        .changedBy(Objects.requireNonNull(change.getChangedBy().value()).toString())
        .changedAt(change.getChangedAt())
        .build();
  }
}
