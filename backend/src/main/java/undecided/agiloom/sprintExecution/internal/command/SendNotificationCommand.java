package undecided.agiloom.sprintExecution.internal.command;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.NotificationType;
import undecided.supporting.snowflake.SnowflakeId;

/** 通知送信コマンド（UC-SP-013）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SendNotificationCommand {
  private @Nullable SnowflakeId sprintId;
  /** 通知を送信する対象として選択した Sprint Backlog項目のID。 */
  private @Nullable SnowflakeId sprintBacklogItemId;
  /** 通知先の従業員ID（1件以上）。 */
  private @Nullable List<SnowflakeId> recipientIds;
  private @Nullable String content;
  private @Nullable NotificationType notificationType;
  /** 通知を送信する従業員のID（EVT-SP-011 の送信者）。 */
  private @Nullable SnowflakeId actorEmployeeId;
}
