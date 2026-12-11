package undecided.agiloom.outcomeAdaptation.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-SR-006「インクリメントがデモされた」（UC-SR-006 後置条件2）。デモを記録するたびに 1 件発行する。
 *
 * <p>フィールドの長さなどの正本は INF-SR-04 と項目辞書とし、EVT-SR-006 のイベント属性一覧は正本にしない。
 *
 * @param demoTargetId デモ対象の ID
 * @param sprintReviewId Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param incrementName デモしたインクリメントの名前
 * @param outcome デモの成否
 * @param result 実施結果（任意）
 * @param failureReason 失敗の理由（成否が失敗のときだけ）
 * @param demonstratedBy デモを記録した従業員の ID（チームの開発者）
 * @param demonstratedAt 実施日時
 */
public record IncrementDemonstrated(
    SnowflakeId demoTargetId,
    SnowflakeId sprintReviewId,
    SnowflakeId sprintId,
    String incrementName,
    DemoOutcome outcome,
    @Nullable String result,
    @Nullable String failureReason,
    SnowflakeId demonstratedBy,
    LocalDateTime demonstratedAt) {}
