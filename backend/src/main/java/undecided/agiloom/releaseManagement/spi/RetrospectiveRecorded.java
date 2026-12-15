package undecided.agiloom.releaseManagement.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-AD-011「レトロスペクティブが記録された」（UC-AD-017 後置条件）。
 *
 * <p>EVT 属性一覧の retrospectiveId・対象 Sprint・開催日時・Keep・Problem・Try・作成者・作成日時を持つ
 * （docs/plans/issue-790-plan.md R4）。
 *
 * @param retrospectiveId 記録したレトロスペクティブの ID
 * @param sprintId 対象のスプリントの ID
 * @param heldAt 開催日時
 * @param keep Keep（未入力なら null）
 * @param problem Problem（未入力なら null）
 * @param tryItem Try（未入力なら null）
 * @param createdBy 作成者（記録した従業員の ID）
 * @param createdAt 作成日時
 */
public record RetrospectiveRecorded(
    SnowflakeId retrospectiveId,
    SnowflakeId sprintId,
    LocalDateTime heldAt,
    @Nullable String keep,
    @Nullable String problem,
    @Nullable String tryItem,
    SnowflakeId createdBy,
    LocalDateTime createdAt) {}
