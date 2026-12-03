package undecided.supporting.databaseDef;

import org.jspecify.annotations.Nullable;

/** カラム情報を表すDTOです。 */
public record ColumnInfo(
    String columnName,
    String dataType,
    @Nullable Boolean nullable,
    @Nullable Boolean primaryKey,
    @Nullable String defaultValue,
    String comment) {}
