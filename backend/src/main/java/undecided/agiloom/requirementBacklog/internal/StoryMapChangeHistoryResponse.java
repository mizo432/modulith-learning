package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map変更履歴レスポンス（UC-BL-023 第3段、INF-BL-21）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class StoryMapChangeHistoryResponse {
  private SnowflakeId id;
  private String changeType;
  private String changeTypeLabel;
  @Nullable private String targetEntity;
  @Nullable private String targetEntityLabel;
  @Nullable private SnowflakeId targetId;
  @Nullable private String changeContent;
  private SnowflakeId changedById;
  private LocalDateTime changedAt;
}
