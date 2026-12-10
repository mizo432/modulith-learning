package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.Notification;
import undecided.agiloom.sprintExecution.spi.NotificationType;

/** 通知送信リクエスト（UC-SP-013）。ID は JSON では文字列で受け取る。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SendNotificationRequest {

  /** 通知先の従業員ID（必須・1件以上、UC-SP-013 制約1）。 */
  @NotEmpty private @Nullable List<@NotBlank String> recipientIds;

  /** 通知内容（必須、UC-SP-013 制約1）。 */
  @NotBlank
  @Size(max = Notification.CONTENT_MAX_LENGTH)
  private @Nullable String content;

  /** 通知種類（必須。MENTION / ASSIGNEE_CHANGE / DUE_DATE / AWAITING_DECISION、UC-SP-013 制約2）。 */
  @NotNull private @Nullable NotificationType notificationType;

  /** 通知を送信する従業員のID（必須、EVT-SP-011 の送信者）。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
