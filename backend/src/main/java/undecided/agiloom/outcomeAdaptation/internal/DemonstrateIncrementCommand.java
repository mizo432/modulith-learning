package undecided.agiloom.outcomeAdaptation.internal;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.DemoOutcome;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * インクリメントデモコマンド（UC-SR-006）。
 *
 * @param sprintId 対象 Sprint の ID
 * @param demoTargetId デモするデモ対象の ID（準備したデモ対象から選ぶ、基本フロー2）
 * @param actorEmployeeId デモを記録する従業員の ID（チームの開発者であることを検証する）
 * @param description 説明（任意。null の場合は準備時の説明を残す、基本フロー3）
 * @param outcome デモの成否（基本フロー5・代替フロー4a）
 * @param result 実施結果（任意、基本フロー5）
 * @param failureReason 失敗の理由（成否が失敗のときは必須、代替フロー4a）
 */
record DemonstrateIncrementCommand(
    SnowflakeId sprintId,
    SnowflakeId demoTargetId,
    SnowflakeId actorEmployeeId,
    @Nullable String description,
    DemoOutcome outcome,
    @Nullable String result,
    @Nullable String failureReason) {}
