package undecided.agiloom.requirementBacklog.internal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** 階層内の項目1件（親または子）の表現。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class BacklogHierarchyEntry {
  private SnowflakeId itemId;
  @Nullable private String title;
  /** 階層レベル（その項目の深さ。ルートの項目を1とする）。 */
  private int level;
}
