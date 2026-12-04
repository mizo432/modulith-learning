package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SprintResponse {
    private SnowflakeId id;
    private String productId;
    private Integer sprintNumber;
    private String title;
    private @Nullable String goal;
    private @Nullable LocalDate startDate;
    private @Nullable LocalDate endDate;
    private SprintStatus status;
    private String teamId;
    private @Nullable String teamName;
    private @Nullable Integer velocity;
    private @Nullable String notes;
    private Boolean isSprintZero;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
