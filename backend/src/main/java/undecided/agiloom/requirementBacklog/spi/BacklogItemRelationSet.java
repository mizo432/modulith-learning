package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログアイテムの関連が設定されたイベント（RDRA EVT-BL-015、UC-BL-021）。
 *
 * @param relationId 設定された関連付けID
 * @param sourceItemId 関連元のバックログアイテムID
 * @param targetItemId 関連先のバックログアイテムID
 * @param relationType 関連種別
 * @param scrumTeamId 所属するスクラムチームID
 * @param actorEmployeeId 関連を設定した従業員ID
 * @param occurredAt 発生日時
 */
public record BacklogItemRelationSet(
    SnowflakeId relationId,
    SnowflakeId sourceItemId,
    SnowflakeId targetItemId,
    BacklogItemRelationType relationType,
    SnowflakeId scrumTeamId,
    SnowflakeId actorEmployeeId,
    LocalDateTime occurredAt) {}
