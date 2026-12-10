package undecided.agiloom.sprintExecution.internal.presentation;

import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.sprintExecution.spi.Notification;
import undecided.agiloom.sprintExecution.spi.NotificationType;
import undecided.supporting.snowflake.SnowflakeId;

/** 通知のレスポンス。ID は JavaScript の Number 精度対策のため文字列で返す。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationResponse {
  private String id;
  private String recipientId;
  private String productId;
  private String title;
  private String content;
  private NotificationType notificationType;
  /** JSON のキーを "isRead" にするため、ラッパー型（getter が getIsRead）で持つ。 */
  private Boolean isRead;
  private LocalDateTime createdAt;

  /** 通知エンティティから応答を作る。 */
  public static NotificationResponse from(Notification notification) {
    return NotificationResponse.builder()
        .id(text(notification.getId()))
        .recipientId(text(notification.getRecipientId()))
        .productId(text(notification.getProductId()))
        .title(notification.getTitle())
        .content(notification.getContent())
        .notificationType(notification.getType())
        .isRead(notification.getIsRead())
        .createdAt(notification.getCreatedAt())
        .build();
  }

  private static String text(SnowflakeId id) {
    return Objects.requireNonNull(id.value()).toString();
  }
}
