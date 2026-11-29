package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.requirementBacklog.spi.UndecidedItemCategory;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class CreateUndecidedItemRequest {
  @NotBlank private String scrumTeamId;
  @NotBlank private String title;
  @NotNull private UndecidedItemCategory category;
  private String details;
  @NotBlank private String actorEmployeeId;
}
