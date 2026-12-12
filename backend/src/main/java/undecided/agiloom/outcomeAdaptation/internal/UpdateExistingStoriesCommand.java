package undecided.agiloom.outcomeAdaptation.internal;

import java.util.List;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackRelatedItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 既存Story更新コマンド（UC-SR-011）。
 *
 * @param sprintId 対象 Sprint の ID
 * @param feedbackId 変更の根拠のフィードバックの ID
 * @param actorEmployeeId 変更する従業員の ID（チームの PO であることを検証する）
 * @param changes 変更（指定した順、代替フロー3a）
 */
record UpdateExistingStoriesCommand(
    SnowflakeId sprintId,
    SnowflakeId feedbackId,
    SnowflakeId actorEmployeeId,
    List<Change> changes) {

  UpdateExistingStoriesCommand {
    changes = List.copyOf(changes);
  }

  /**
   * 1 項目への変更。
   *
   * @param item 変更の対象の Epic・Feature・Story
   * @param changeContent 変更内容
   */
  record Change(ReviewFeedbackRelatedItem item, String changeContent) {}
}
