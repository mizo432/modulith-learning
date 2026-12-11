package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ソース管理情報が Sprint Backlog項目に関連付けられたことを表すイベント（EVT-SP-014、UC-SP-018）。
 *
 * @param linkId 関連付けのID
 * @param sprintId 対象スプリントのID
 * @param sprintBacklogItemId 関連付け先の Sprint Backlog項目ID
 * @param linkType ソース管理情報の種別
 * @param identifier 識別子（コミットSHA、ブランチ名、PR番号）
 * @param title ES-03 から取得したタイトル（無い場合は null）
 * @param url ES-03 上の URL（ブランチなど無い場合は null）
 * @param linkedBy 関連付けた従業員のID
 * @param occurredAt イベントの発生日時
 */
public record SprintBacklogItemSourceControlLinked(
    SnowflakeId linkId,
    SnowflakeId sprintId,
    SnowflakeId sprintBacklogItemId,
    SourceControlLinkType linkType,
    String identifier,
    @Nullable String title,
    @Nullable String url,
    SnowflakeId linkedBy,
    LocalDateTime occurredAt) {}
