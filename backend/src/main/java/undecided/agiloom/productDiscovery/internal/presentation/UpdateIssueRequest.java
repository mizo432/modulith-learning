package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.agiloom.productDiscovery.spi.IssueStatus;

/** 課題更新リクエスト（UC-DIS-008）。報告者は更新対象外のため持たない。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateIssueRequest {
  @NotBlank
  @Size(max = Issue.TITLE_MAX_LENGTH)
  private String title;

  private String background;

  private String impact;

  @NotNull private IssueStatus status;
}
