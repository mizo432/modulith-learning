package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class UpdateRegisteredIssueRequest {
  @NotBlank private String title;
  @NotBlank private String details;
  private String impact;
  private String background;
  @NotBlank private String status;
  private String urgency;
  @NotBlank private String actorEmployeeId;
}
