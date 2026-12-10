package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.Valid;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.command.RecordDailyScrumCommand;
import undecided.agiloom.sprintExecution.internal.command.RecordDailyScrumCommandService;
import undecided.agiloom.sprintExecution.internal.query.DailyScrumQueryService;
import undecided.agiloom.sprintExecution.spi.DailyScrum;
import undecided.supporting.snowflake.SnowflakeId;

/** デイリースクラムのコマンド系API（UC-SP-016 デイリースクラムを記録する）。 */
@RestController
public class DailyScrumCommandController {

  private final RecordDailyScrumCommandService recordDailyScrumCommandService;
  private final DailyScrumQueryService dailyScrumQueryService;

  public DailyScrumCommandController(
      RecordDailyScrumCommandService recordDailyScrumCommandService,
      DailyScrumQueryService dailyScrumQueryService) {
    this.recordDailyScrumCommandService = recordDailyScrumCommandService;
    this.dailyScrumQueryService = dailyScrumQueryService;
  }

  /** スプリントに当日のデイリースクラムを記録する。 */
  @PostMapping("/api/v1/sprints/{sprintId}/daily-scrums")
  public ResponseEntity<DailyScrumResponse> recordDailyScrum(
      @PathVariable String sprintId, @Valid @RequestBody RecordDailyScrumRequest request) {
    RecordDailyScrumCommand command =
        RecordDailyScrumCommand.builder()
            .sprintId(Ids.of(sprintId))
            .yesterdayWork(request.getYesterdayWork())
            .todayWork(request.getTodayWork())
            .blockers(request.getBlockers())
            .goalStatus(request.getGoalStatus())
            .planAdjustment(request.getPlanAdjustment())
            .actorEmployeeId(Ids.of(Objects.requireNonNull(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = recordDailyScrumCommandService.execute(command);
    DailyScrum dailyScrum = dailyScrumQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(DailyScrumResponse.from(dailyScrum));
  }
}
