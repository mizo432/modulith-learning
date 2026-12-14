package undecided.agiloom.releaseManagement.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-AD-005「デプロイが実行された」（UC-AD-007 後置条件）。
 *
 * <p>EVT 属性一覧の deployResultId・環境・バージョン・状態・実行者・デプロイ開始日時・デプロイ終了日時を持つ。関連付けたリリース計画を
 * 受信側が特定できるよう、リリース計画の ID も持つ。実行者は従業員の ID で持つ（docs/plans/issue-780-plan.md D5）。
 *
 * @param deployResultId 登録したデプロイ結果の ID
 * @param releasePlanId 関連付けたリリース計画の ID
 * @param environment デプロイ対象環境
 * @param deployVersion デプロイしたバージョン
 * @param status 登録したデプロイ結果の状態
 * @param executedBy デプロイを実行した従業員の ID（開発者）
 * @param startedAt デプロイ開始日時
 * @param finishedAt デプロイ終了日時（デプロイ中なら null）
 */
public record DeployExecuted(
    SnowflakeId deployResultId,
    SnowflakeId releasePlanId,
    String environment,
    String deployVersion,
    DeployResultStatus status,
    SnowflakeId executedBy,
    LocalDateTime startedAt,
    @Nullable LocalDateTime finishedAt) {}
