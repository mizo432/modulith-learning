package undecided.agiloom.outcomeAdaptation.internal;

import java.util.List;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackCategory;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック分類コマンド（UC-SR-008）。1 件の分類（基本フロー）と一括分類（代替フロー2a）を同じコマンドで扱う。
 *
 * @param sprintId 対象 Sprint の ID
 * @param actorEmployeeId 分類する従業員の ID（チームの PO であることを検証する）
 * @param feedbackIds 分類するフィードバックの ID（1 件以上・重複なしであることはサービスで検証する）。指定した順で結果を返す
 * @param category 適用する分類
 */
record ClassifyReviewFeedbackCommand(
    SnowflakeId sprintId,
    SnowflakeId actorEmployeeId,
    List<SnowflakeId> feedbackIds,
    ReviewFeedbackCategory category) {

  ClassifyReviewFeedbackCommand {
    feedbackIds = List.copyOf(feedbackIds);
  }
}
