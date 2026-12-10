package undecided.agiloom.outcomeAdaptation.spi;

import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-SR-002「Sprint Reviewが準備された」（UC-SR-002 後置条件3）。
 *
 * @param sprintReviewId 準備した Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param preparedBy 準備した従業員の ID（SR-02 制約1 によりチームの PO・SM・開発者）
 * @param preparedAt 準備日時
 * @param summary 成果（任意）
 * @param demoTargetIncrementNames デモ対象インクリメントの名前（デモ対象なしで準備した場合は空）
 */
public record SprintReviewPrepared(
    SnowflakeId sprintReviewId,
    SnowflakeId sprintId,
    SnowflakeId preparedBy,
    LocalDateTime preparedAt,
    @Nullable String summary,
    List<String> demoTargetIncrementNames) {

  public SprintReviewPrepared {
    demoTargetIncrementNames = List.copyOf(demoTargetIncrementNames);
  }
}
