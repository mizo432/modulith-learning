package undecided.agiloom.outcomeAdaptation.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-SR-011「既存Storyが更新された」（UC-SR-011 後置条件）。変更を記録した項目ごとに 1 件発行する（設計判断R6）。
 *
 * <p>対象は Story に限らず Feature・Epic も含む（UC の説明、制約1）。EVT-SR-011 のイベント属性一覧（storyId だけ、変更内容は
 * 任意・1000文字）は正本にしない。対象項目の実体を持つモジュールは、このイベントを購読して反映できる（設計判断R2）。
 *
 * @param changeId 変更記録の ID
 * @param feedbackId 変更の根拠のフィードバックの ID
 * @param sprintReviewId Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param itemType 変更の対象の種別
 * @param itemId 変更の対象の ID
 * @param changeContent 変更内容
 * @param changedBy 変更した従業員（PO）の ID
 * @param changedAt 変更日時
 */
public record ExistingStoryUpdated(
    SnowflakeId changeId,
    SnowflakeId feedbackId,
    SnowflakeId sprintReviewId,
    SnowflakeId sprintId,
    ReviewFeedbackRelatedItemType itemType,
    SnowflakeId itemId,
    String changeContent,
    SnowflakeId changedBy,
    LocalDateTime changedAt) {}
