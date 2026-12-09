package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;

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
}
