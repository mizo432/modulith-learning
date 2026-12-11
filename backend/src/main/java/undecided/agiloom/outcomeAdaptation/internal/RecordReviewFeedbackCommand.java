package undecided.agiloom.outcomeAdaptation.internal;

import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ステークホルダーフィードバック記録コマンド（UC-SR-007）。
 *
 * @param sprintId 対象 Sprint の ID
 * @param actorEmployeeId 記録する従業員の ID（チームの PO・SM、またはステークホルダーの参加者であることを検証する）
 * @param content 内容
 * @param speaker 発言者
 * @param supplement 補足（任意）
 * @param relatedItems 関連する Story・Feature・Epic（なければ空）。並び順のまま保存する
 * @param attachments 添付資料の参照（なければ空）。並び順のまま保存する
 */
record RecordReviewFeedbackCommand(
    SnowflakeId sprintId,
    SnowflakeId actorEmployeeId,
    String content,
    String speaker,
    @Nullable String supplement,
    List<ReviewFeedbackRelatedItem> relatedItems,
    List<String> attachments) {

  RecordReviewFeedbackCommand {
    relatedItems = List.copyOf(relatedItems);
    attachments = List.copyOf(attachments);
  }
}
