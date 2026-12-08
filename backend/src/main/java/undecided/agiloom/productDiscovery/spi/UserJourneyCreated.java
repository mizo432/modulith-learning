package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ユーザージャーニーが作成されたことを表すイベント（EVT-DIS-014）。
 *
 * @param userJourneyId 作成されたユーザージャーニーのID
 * @param personaId 関連するペルソナのID
 * @param title ジャーニー名
 * @param scene 場面（任意）
 * @param action 行動
 * @param problem 課題
 * @param emotion 感情（任意）
 * @param opportunity 機会（任意）
 * @param occurredAt イベントの発生日時
 */
public record UserJourneyCreated(
    SnowflakeId userJourneyId,
    SnowflakeId personaId,
    String title,
    @Nullable String scene,
    String action,
    String problem,
    @Nullable String emotion,
    @Nullable String opportunity,
    LocalDateTime occurredAt) {}
