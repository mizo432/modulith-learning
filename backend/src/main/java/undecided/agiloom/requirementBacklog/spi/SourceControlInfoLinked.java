package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ソース管理情報が関連付けられたイベント（RDRA EVT-BL-019、UC-BL-025）。
 *
 * @param linkId 関連付けられたリンクID
 * @param backlogItemId 関連付け先のバックログ項目ID
 * @param linkType ソース管理情報の種別
 * @param identifier 識別子（コミットハッシュ、ブランチ名、PR番号等）
 * @param scrumTeamId 所属するスクラムチームID
 * @param actorEmployeeId 関連付けた従業員ID
 * @param occurredAt 発生日時
 */
public record SourceControlInfoLinked(
    SnowflakeId linkId,
    SnowflakeId backlogItemId,
    SourceControlLinkType linkType,
    String identifier,
    SnowflakeId scrumTeamId,
    SnowflakeId actorEmployeeId,
    LocalDateTime occurredAt) {}
