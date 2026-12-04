package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** バックログ項目の階層（親・子）の取得結果（INF-BL-06）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class BacklogHierarchyResponse {
  private SnowflakeId backlogItemId;
  /** 親項目（親が設定されていない場合は null）。 */
  @Nullable private BacklogHierarchyEntry parent;
  /** 子項目の一覧。 */
  private List<BacklogHierarchyEntry> children;
}
