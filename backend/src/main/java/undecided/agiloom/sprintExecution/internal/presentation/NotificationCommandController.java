package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.command.SendNotificationCommand;
import undecided.agiloom.sprintExecution.internal.command.SendNotificationCommandService;
import undecided.agiloom.sprintExecution.internal.query.NotificationQueryService;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 通知のコマンド系API（UC-SP-013 通知を送信する、SCR-015 Sprint Board）。
 *
 * <p>通知（NT）領域に同名のコントローラ（{@code undecided.notification.internal}）があるため、Bean 名を明示する。
 */
@RestController("sprintNotificationCommandController")
public class NotificationCommandController {

  private final SendNotificationCommandService sendNotificationCommandService;
  private final NotificationQueryService notificationQueryService;

  public NotificationCommandController(
      SendNotificationCommandService sendNotificationCommandService,
      NotificationQueryService notificationQueryService) {
    this.sendNotificationCommandService = sendNotificationCommandService;
    this.notificationQueryService = notificationQueryService;
  }

  /** 選択した Sprint Backlog項目について、通知先ごとに通知を送信する。 */
  @PostMapping("/api/v1/sprints/{sprintId}/backlog-items/{sprintBacklogItemId}/notifications")
  public ResponseEntity<List<NotificationResponse>> sendNotification(
      @PathVariable String sprintId,
      @PathVariable String sprintBacklogItemId,
      @Valid @RequestBody SendNotificationRequest request) {
    // String→SnowflakeId の変換器は登録されていないため、既存のスプリント API と同じく文字列で受けて変換する
    SendNotificationCommand command =
        SendNotificationCommand.builder()
            .sprintId(idOf(sprintId))
            .sprintBacklogItemId(idOf(sprintBacklogItemId))
            .recipientIds(
                Objects.requireNonNull(request.getRecipientIds()).stream()
                    .map(NotificationCommandController::idOf)
                    .toList())
            .content(request.getContent())
            .notificationType(request.getNotificationType())
            .actorEmployeeId(idOf(Objects.requireNonNull(request.getActorEmployeeId())))
            .build();

    List<SnowflakeId> ids = sendNotificationCommandService.execute(command);
    return ResponseEntity.ok(
        notificationQueryService.findAllById(ids).stream().map(NotificationResponse::from).toList());
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
