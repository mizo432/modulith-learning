package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.supporting.snowflake.SnowflakeId;

/** バックログアイテムの関連付け（関連元・関連先の両方向）の取得結果。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class BacklogItemRelationsResponse {
  private SnowflakeId backlogItemId;
  private List<BacklogItemRelationResponse> relations;
}
