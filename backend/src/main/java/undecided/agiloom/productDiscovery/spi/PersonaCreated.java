package undecided.agiloom.productDiscovery.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ペルソナが作成されたことを表すイベント（EVT-DIS-012）。
 *
 * @param personaId 作成されたペルソナのID
 * @param name ペルソナ名
 * @param occurredAt イベントの発生日時
 */
public record PersonaCreated(SnowflakeId personaId, String name, LocalDateTime occurredAt) {}
