package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.requirementBacklog.spi.UndecidedItemStatus;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class UpdateUndecidedItemStatusRequest {
  @NotNull private UndecidedItemStatus status;
  private String decisionContent;
  private String rejectionReason;
  @NotBlank private String actorEmployeeId;
}
