package undecided.agiloom.outcomeAdaptation.spi;

import java.time.LocalDateTime;
import java.util.List;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-SR-007「フィードバックが記録された」（UC-SR-007 後置条件3）。
 *
 * <p>フィールドの長さなどの正本は INF-SR-05 と項目辞書とし、EVT-SR-007 のイベント属性一覧は正本にしない。
 *
 * @param feedbackId フィードバックの ID
 * @param sprintReviewId Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param content 内容
 * @param speaker 発言者
 * @param relatedItems 関連する Story・Feature・Epic（なければ空）
 * @param recordedBy 記録した従業員の ID
 * @param recordedAt 記録日時
 */
public record ReviewFeedbackRecorded(
    SnowflakeId feedbackId,
    SnowflakeId sprintReviewId,
    SnowflakeId sprintId,
    String content,
    String speaker,
    List<ReviewFeedbackRelatedItem> relatedItems,
    SnowflakeId recordedBy,
    LocalDateTime recordedAt) {

  public ReviewFeedbackRecorded {
    relatedItems = List.copyOf(relatedItems);
  }
}
