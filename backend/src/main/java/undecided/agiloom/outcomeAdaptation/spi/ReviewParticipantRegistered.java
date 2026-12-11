package undecided.agiloom.outcomeAdaptation.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-SR-003「Review参加者が登録された」（UC-SR-003 後置条件2）。登録した参加者 1 件ごとに発行する。
 *
 * @param participantId 登録した参加者の ID
 * @param sprintReviewId 参加者を登録した Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param name 参加者名
 * @param role 役割
 * @param registeredBy 登録した従業員の ID（チームの PO・SM）
 * @param registeredAt 登録日時
 */
public record ReviewParticipantRegistered(
    SnowflakeId participantId,
    SnowflakeId sprintReviewId,
    SnowflakeId sprintId,
    String name,
    ReviewParticipantRole role,
    SnowflakeId registeredBy,
    LocalDateTime registeredAt) {}
