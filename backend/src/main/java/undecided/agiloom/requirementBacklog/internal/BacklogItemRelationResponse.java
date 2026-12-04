package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelationType;
import undecided.supporting.snowflake.SnowflakeId;

/** 関連付け1件分の表示情報。相手項目は関連の向きに対して反対側の項目を指す。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class BacklogItemRelationResponse {
  private SnowflakeId relationId;
  private SnowflakeId relatedItemId;
  @Nullable private String relatedItemTitle;
  private BacklogItemRelationType relationType;
  private String relationTypeLabel;
  private String description;
  /** true のとき、この項目が関連元（この項目から相手への関連）。 */
  private boolean outgoing;
  private LocalDateTime createdAt;
}
