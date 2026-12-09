package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Kano質問票が作成されたことを表すイベント（EVT-DIS-017）。
 *
 * @param kanoEvaluationId 作成された Kano評価のID
 * @param requestId 関連する要望のID
 * @param questionId 質問ID（任意）
 * @param functionalQuestion 機能的質問（機能がある場合の質問）
 * @param nonFunctionalQuestion 非機能的質問（機能がない場合の質問）
 * @param occurredAt イベントの発生日時
 */
public record KanoQuestionnaireCreated(
    SnowflakeId kanoEvaluationId,
    SnowflakeId requestId,
    @Nullable String questionId,
    String functionalQuestion,
    String nonFunctionalQuestion,
    LocalDateTime occurredAt) {}
