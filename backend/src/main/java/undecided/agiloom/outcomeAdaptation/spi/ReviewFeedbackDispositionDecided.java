package undecided.agiloom.outcomeAdaptation.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-SR-009「フィードバックの対応方針が決定された」（UC-SR-009 後置条件3）。初めて決定したときも、決め直したときも発行する。
 *
 * <p>対応方針の値と判断理由の必須性の正本は UC-SR-009 本文と INF-SR-06・INF-SR-13 とし、EVT-SR-009 のイベント属性一覧
 * （「対応/延期/見送り」、判断理由は任意）は正本にしない。確認対象者・確認事項は EVT-SR-009 にも INF-SR-06 にもないため載せない。
 *
 * @param dispositionId 対応方針の ID
 * @param feedbackId フィードバックの ID
 * @param sprintReviewId Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param disposition 対応方針
 * @param reason 判断理由
 * @param decidedBy 判断した従業員（PO）の ID
 * @param decidedAt 決定日時
 */
public record ReviewFeedbackDispositionDecided(
    SnowflakeId dispositionId,
    SnowflakeId feedbackId,
    SnowflakeId sprintReviewId,
    SnowflakeId sprintId,
    ReviewFeedbackDispositionType disposition,
    String reason,
    SnowflakeId decidedBy,
    LocalDateTime decidedAt) {}
