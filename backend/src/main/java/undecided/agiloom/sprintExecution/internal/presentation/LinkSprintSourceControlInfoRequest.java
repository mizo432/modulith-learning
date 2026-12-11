package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItemSourceControlLink;

/** ソース管理情報関連付けリクエスト（UC-SP-018）。ID は JSON では文字列で受け取る。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LinkSprintSourceControlInfoRequest {

  /** 選択したソース管理情報の種別（必須。COMMIT／BRANCH／PULL_REQUEST）。 */
  @NotNull private @Nullable SourceControlLinkType linkType;

  /** 選択したソース管理情報の識別子（必須。ES-03 の候補の identifier）。 */
  @NotBlank
  @Size(max = SprintBacklogItemSourceControlLink.IDENTIFIER_MAX_LENGTH)
  private @Nullable String identifier;

  /** 関連付ける従業員のID（必須、EVT-SP-014 の linked_by）。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
