package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class AddBacklogItemCommentRequest {
  private SnowflakeId authorEmployeeId;
  @NotBlank private String authorName;
  @NotBlank @Size(max = 2000) private String body;
  /** 親コメントのID（返信の場合）。ルートコメントの場合はnull。 */
  @Nullable private SnowflakeId parentCommentId;

  /** メンション先の従業員ID一覧（メンションなしの場合はnull）。 */
  @Nullable private List<SnowflakeId> mentionedEmployeeIds;
}
