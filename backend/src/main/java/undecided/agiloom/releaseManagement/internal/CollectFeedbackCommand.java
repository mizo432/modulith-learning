package undecided.agiloom.releaseManagement.internal;

import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック収集コマンド（UC-AD-015）。プロダクトでの役割は判定しないため、操作者の ID は持たない
 * （docs/plans/issue-788-plan.md F1）。
 *
 * @param releasePlanId 対象のリリース計画の ID
 * @param userName 利用者名
 * @param content フィードバック内容
 * @param category 分類（任意。null または空白なら未入力）
 * @param importance 重要度（任意。UC の「評価」。null または空白なら未入力）
 */
record CollectFeedbackCommand(
    SnowflakeId releasePlanId,
    String userName,
    String content,
    @Nullable String category,
    @Nullable String importance) {}
