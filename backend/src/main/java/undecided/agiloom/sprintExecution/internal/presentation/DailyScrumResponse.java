package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.DailyScrum;
import undecided.supporting.snowflake.SnowflakeId;

/** デイリースクラムの記録のレスポンス。ID は JavaScript の Number 精度対策のため文字列で返す。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DailyScrumResponse {
  private String id;
  private String sprintId;
  private String teamMemberId;
  private LocalDate scrumDate;
  private @Nullable String yesterdayWork;
  private @Nullable String todayWork;
  private @Nullable String blockers;
  private String goalStatus;
  private @Nullable String planAdjustment;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;

  /** デイリースクラムの記録エンティティから応答を作る。 */
  public static DailyScrumResponse from(DailyScrum dailyScrum) {
    return DailyScrumResponse.builder()
        .id(text(dailyScrum.getId()))
        .sprintId(text(dailyScrum.getSprintId()))
        .teamMemberId(text(dailyScrum.getTeamMemberId()))
        .scrumDate(dailyScrum.getScrumDate())
        .yesterdayWork(dailyScrum.getYesterdayWork())
        .todayWork(dailyScrum.getTodayWork())
        .blockers(dailyScrum.getBlockers())
        .goalStatus(dailyScrum.getGoalStatus())
        .planAdjustment(dailyScrum.getPlanAdjustment())
        .createdAt(dailyScrum.getCreatedAt())
        .updatedAt(dailyScrum.getUpdatedAt())
        .build();
  }

  private static String text(SnowflakeId id) {
    return Objects.requireNonNull(id.value()).toString();
  }
}
