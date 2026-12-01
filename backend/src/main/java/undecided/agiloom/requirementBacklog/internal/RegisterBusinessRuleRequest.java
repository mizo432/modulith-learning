package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

/** 業務ルール登録リクエスト（UC-BL-014）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class RegisterBusinessRuleRequest {
  @NotBlank
  @Size(max = BacklogItem.BUSINESS_RULE_CONTENT_MAX_LENGTH)
  private String content;

  private String exception;
  private String acceptanceCriteria;

  @NotNull private SnowflakeId actorEmployeeId;
}
