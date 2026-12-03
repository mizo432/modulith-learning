package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.requirementBacklog.spi.FeedbackCategory;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class CreateFeedbackRequest {
  @NotBlank private String scrumTeamId;
  @NotBlank private String content;
  private Integer rating;
  private String problemId;
  private FeedbackCategory category;
  @NotBlank private String actorEmployeeId;
}
