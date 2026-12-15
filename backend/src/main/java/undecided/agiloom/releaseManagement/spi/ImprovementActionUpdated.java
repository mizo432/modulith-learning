package undecided.agiloom.releaseManagement.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-AD-013「改善アクションが更新された」（UC-AD-020 後置条件）。
 *
 * <p>EVT 属性一覧の「更新内容」は更新後の進捗として持ち、状態（更新後）も持つ。更新者は従業員の ID で持つ。関連付いたレトロスペク
 * ティブを受信側が特定できるよう、レトロスペクティブの ID も持つ（docs/plans/issue-793-plan.md P5）。
 *
 * @param improvementActionId 更新した改善アクションの ID
 * @param retrospectiveId 改善アクションが関連付くレトロスペクティブの ID
 * @param progress 更新後の進捗
 * @param status 更新後の状態
 * @param updatedBy 更新した従業員の ID（SM または開発者）
 * @param updatedAt 更新日時
 */
public record ImprovementActionUpdated(
    SnowflakeId improvementActionId,
    SnowflakeId retrospectiveId,
    String progress,
    ImprovementActionStatus status,
    SnowflakeId updatedBy,
    LocalDateTime updatedAt) {}
