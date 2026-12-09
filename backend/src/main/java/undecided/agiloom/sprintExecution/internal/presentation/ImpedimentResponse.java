package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** 障害のレスポンス。ID は JavaScript の Number 精度対策のため文字列で返す。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ImpedimentResponse {
  private String id;
  private String sprintId;
  private String title;
  private String description;
  private @Nullable String impact;
  private @Nullable String assigneeId;
  private ImpedimentStatus status;
  private @Nullable LocalDateTime resolvedAt;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;

  /** 障害エンティティから応答を作る。 */
  public static ImpedimentResponse from(Impediment impediment) {
    return ImpedimentResponse.builder()
        .id(Objects.requireNonNull(text(impediment.getId())))
        .sprintId(Objects.requireNonNull(text(impediment.getSprintId())))
        .title(impediment.getTitle())
        .description(impediment.getDescription())
        .impact(impediment.getImpact())
        .assigneeId(text(impediment.getAssigneeId()))
        .status(impediment.getStatus())
        .resolvedAt(impediment.getResolvedAt())
        .createdAt(impediment.getCreatedAt())
        .updatedAt(impediment.getUpdatedAt())
        .build();
  }

  private static @Nullable String text(@Nullable SnowflakeId id) {
    return id == null ? null : Objects.requireNonNull(id.value()).toString();
  }
}
