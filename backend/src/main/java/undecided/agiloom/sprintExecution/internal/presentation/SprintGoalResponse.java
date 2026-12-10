package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.SprintGoal;

/** Sprint Goalのレスポンス。ID は JavaScript の Number 精度対策のため文字列で返す。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SprintGoalResponse {
  private String id;
  private String sprintId;
  private String goalDescription;
  private @Nullable String relatedItems;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;

  /** Sprint Goal エンティティから応答を作る。 */
  public static SprintGoalResponse from(SprintGoal sprintGoal) {
    return SprintGoalResponse.builder()
        .id(Objects.requireNonNull(sprintGoal.getId().value()).toString())
        .sprintId(Objects.requireNonNull(sprintGoal.getSprintId().value()).toString())
        .goalDescription(sprintGoal.getGoalDescription())
        .relatedItems(sprintGoal.getRelatedItems())
        .createdAt(sprintGoal.getCreatedAt())
        .updatedAt(sprintGoal.getUpdatedAt())
        .build();
  }
}
