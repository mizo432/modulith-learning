package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.internal.query.SprintProgress;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;

/** スプリント進捗のレスポンス（UC-SP-014）。ID は JavaScript の Number 精度対策のため文字列で返す。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SprintProgressResponse {
  private String sprintId;
  private String title;
  private @Nullable LocalDate startDate;
  private @Nullable LocalDate endDate;
  private SprintStatus status;
  private Map<TaskStatus, Long> statusCounts;
  private long totalItemCount;
  private long doneItemCount;
  private int progressRate;
  private List<SprintBacklogItemResponse> items;
  private List<ImpedimentResponse> risks;
  private List<DependencyResponse> dependencies;

  /** スプリント進捗から応答を作る。 */
  public static SprintProgressResponse from(SprintProgress progress) {
    Sprint sprint = progress.sprint();
    return SprintProgressResponse.builder()
        .sprintId(Objects.requireNonNull(sprint.getId().value()).toString())
        .title(sprint.getTitle())
        .startDate(sprint.getStartDate())
        .endDate(sprint.getEndDate())
        .status(sprint.getStatus())
        .statusCounts(progress.statusCounts())
        .totalItemCount(progress.totalItemCount())
        .doneItemCount(progress.doneItemCount())
        .progressRate(progress.progressRate())
        .items(progress.items().stream().map(SprintBacklogItemResponse::from).toList())
        .risks(progress.risks().stream().map(ImpedimentResponse::from).toList())
        .dependencies(progress.dependencies().stream().map(DependencyResponse::from).toList())
        .build();
  }
}
