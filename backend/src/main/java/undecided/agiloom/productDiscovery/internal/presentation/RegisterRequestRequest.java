package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.Request;
import undecided.supporting.snowflake.SnowflakeId;

/** 要望登録リクエスト（UC-DIS-013）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterRequestRequest {
  @NotNull private SnowflakeId issueId;

  @NotBlank
  @Size(max = Request.TITLE_MAX_LENGTH)
  private String title;

  @NotBlank
  @Size(max = Request.CONTENT_MAX_LENGTH)
  private String content;

  @Size(max = Request.SUBMITTER_MAX_LENGTH)
  private String submitter;
}
