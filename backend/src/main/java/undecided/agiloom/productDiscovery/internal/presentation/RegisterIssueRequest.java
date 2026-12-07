package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.Issue;

/** 課題登録リクエスト（UC-DIS-007）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterIssueRequest {
  @NotBlank
  @Size(max = Issue.TITLE_MAX_LENGTH)
  private String title;

  private String background;

  private String impact;

  @Size(max = Issue.REPORTER_MAX_LENGTH)
  private String reporter;
}
