package undecided.agiloom.sprintExecution.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 依存関係が定義されたことを表すイベント（EVT-SP-010、UC-SP-012）。
 *
 * @param dependencyId 定義された依存関係のID
 * @param sprintId 対象スプリントのID
 * @param sourceItemId 依存元のSprint Backlog項目ID
 * @param targetItemId 依存先のSprint Backlog項目ID
 * @param dependencyType 依存関係の種類
 * @param description 依存関係の説明（未指定の場合は null）
 * @param definedBy 依存関係を定義した従業員のID
 * @param occurredAt イベントの発生日時
 */
public record DependencyDefined(
    SnowflakeId dependencyId,
    SnowflakeId sprintId,
    SnowflakeId sourceItemId,
    SnowflakeId targetItemId,
    DependencyType dependencyType,
    @Nullable String description,
    SnowflakeId definedBy,
    LocalDateTime occurredAt) {}
