package undecided.agiloom.outcomeAdaptation.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-SR-008「フィードバックが分類された」（UC-SR-008 後置条件2）。一括分類では、分類したフィードバックごとに 1 件ずつ発行する。
 *
 * <p>フィールドの型などの正本は INF-SR-05 と項目辞書とし、EVT-SR-008 のイベント属性一覧は正本にしない。任意属性の優先度は、
 * UC-SR-008 に入力する手順がないため持たない。分類した従業員は INF-SR-05 にないため DB には持たず、このイベントにだけ載せる。
 *
 * @param feedbackId フィードバックの ID
 * @param sprintReviewId Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param category 分類
 * @param classifiedBy 分類した従業員（PO）の ID
 * @param classifiedAt 分類日時
 */
public record ReviewFeedbackClassified(
    SnowflakeId feedbackId,
    SnowflakeId sprintReviewId,
    SnowflakeId sprintId,
    ReviewFeedbackCategory category,
    SnowflakeId classifiedBy,
    LocalDateTime classifiedAt) {}
