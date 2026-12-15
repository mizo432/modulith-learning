package undecided.agiloom.releaseManagement.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-AD-010「フィードバックが収集された」（UC-AD-015 後置条件）。
 *
 * <p>EVT 属性一覧の feedbackId・利用者名・内容・分類・重要度・作成日時を持つ。関連付けたリリース計画を受信側が特定できるよう、
 * リリース計画の ID も持つ（docs/plans/issue-788-plan.md）。
 *
 * @param feedbackId 登録したフィードバックの ID
 * @param releasePlanId 関連付けたリリース計画の ID
 * @param userName 利用者名
 * @param content フィードバック内容
 * @param category 分類（未入力なら null）
 * @param importance 重要度（未入力なら null）
 * @param createdAt 作成日時
 */
public record FeedbackCollected(
    SnowflakeId feedbackId,
    SnowflakeId releasePlanId,
    String userName,
    String content,
    @Nullable String category,
    @Nullable String importance,
    LocalDateTime createdAt) {}
