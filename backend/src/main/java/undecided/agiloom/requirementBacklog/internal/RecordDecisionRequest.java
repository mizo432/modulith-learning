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
class RecordDecisionRequest {
  @NotBlank private String scrumTeamId;
  @NotBlank private String content;
  @NotBlank private String rationale;
  @NotBlank private String deciderEmployeeId;
  private String impactScope;
  @NotBlank private String actorEmployeeId;
}
