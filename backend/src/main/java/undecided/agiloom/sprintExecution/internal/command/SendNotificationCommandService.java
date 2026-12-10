package undecided.agiloom.sprintExecution.internal.command;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.NotificationRepository;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Notification;
import undecided.agiloom.sprintExecution.spi.NotificationSent;
import undecided.agiloom.sprintExecution.spi.NotificationType;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 通知送信コマンドサービス（UC-SP-013）。
 *
 * <p>選択した Sprint Backlog項目について、通知先ごとに通知（INF-SP-06）を未読で登録し、登録した通知ごとに
 * EVT-SP-011（{@link NotificationSent}）を発行する。メール等の外部配信は行わない（イベントの購読側の責務）。
 */
@Service
@Transactional
public class SendNotificationCommandService {

  private final SprintRepository sprintRepository;
  private final SprintBacklogItemRepository sprintBacklogItemRepository;
  private final NotificationRepository notificationRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public SendNotificationCommandService(
      SprintRepository sprintRepository,
      SprintBacklogItemRepository sprintBacklogItemRepository,
      NotificationRepository notificationRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintRepository = sprintRepository;
    this.sprintBacklogItemRepository = sprintBacklogItemRepository;
    this.notificationRepository = notificationRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 通知を送信する。
   *
   * @param command 送信内容
   * @return 登録した通知のID（重複を除いた通知先の指定順）
   * @throws IllegalArgumentException 入力が不足・不正な場合（通知先・通知内容の未入力、通知内容の文字数超過を含む）
   * @throws EntityNotFoundException 対象スプリント、Sprint Backlog項目が存在しない（論理削除済み・別スプリント所属を含む）場合
   */
  public List<SnowflakeId> execute(@NonNull SendNotificationCommand command) {
    SnowflakeId sprintId = require(command.getSprintId(), "sprintId");
    SnowflakeId itemId = require(command.getSprintBacklogItemId(), "sprintBacklogItemId");
    List<SnowflakeId> recipientIds = checkRecipients(command.getRecipientIds());
    String content = checkContent(command.getContent());
    NotificationType type = require(command.getNotificationType(), "notificationType");
    SnowflakeId senderId = require(command.getActorEmployeeId(), "actorEmployeeId");

    Sprint sprint =
        sprintRepository
            .findById(sprintId)
            .filter(found -> found.getDeletedAt() == null)
            .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
    SprintBacklogItem item =
        sprintBacklogItemRepository
            .findById(itemId)
            .filter(found -> found.getDeletedAt() == null)
            .filter(found -> sprintId.equals(found.getSprintId()))
            .orElseThrow(
                () -> new EntityNotFoundException("Sprint Backlog item not found: " + itemId.value()));

    String title = titleOf(type, item);
    LocalDateTime now = LocalDateTime.now(clock);
    List<Notification> saved =
        recipientIds.stream()
            .map(
                recipientId ->
                    notificationRepository.save(
                        Notification.create(
                            snowflakeIdGenerator.nextIdValue(),
                            recipientId,
                            sprint.getProductId(),
                            title,
                            content,
                            type,
                            false,
                            now,
                            now,
                            null)))
            .toList();

    for (Notification notification : saved) {
      eventPublisher.publishEvent(
          new NotificationSent(
              notification.getId(),
              sprintId,
              itemId,
              notification.getRecipientId(),
              notification.getTitle(),
              notification.getContent(),
              notification.getType(),
              senderId,
              now));
    }
    return saved.stream().map(Notification::getId).toList();
  }

  /** 通知先は必須・1件以上。重複は1件にまとめ、指定順を保つ。 */
  private static List<SnowflakeId> checkRecipients(@Nullable List<SnowflakeId> recipientIds) {
    if (recipientIds == null || recipientIds.isEmpty()) {
      throw new IllegalArgumentException("Notification recipientIds must not be empty");
    }
    if (recipientIds.stream().anyMatch(Objects::isNull)) {
      throw new IllegalArgumentException("Notification recipientIds must not contain null");
    }
    return List.copyOf(new LinkedHashSet<>(recipientIds));
  }

  /** 通知内容は必須（空白のみは未入力）・最大 {@link Notification#CONTENT_MAX_LENGTH} 文字。 */
  private static String checkContent(@Nullable String content) {
    if (content == null || content.isBlank()) {
      throw new IllegalArgumentException("Notification content must not be blank");
    }
    if (content.length() > Notification.CONTENT_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Notification content must be at most "
              + Notification.CONTENT_MAX_LENGTH
              + " characters");
    }
    return content;
  }

  /**
   * タイトルは UC の入力項目に無いが列は必須のため、「【種別ラベル】作業内容」で生成し、最大
   * {@link Notification#TITLE_MAX_LENGTH} 文字に切り詰める。
   */
  private static String titleOf(NotificationType type, SprintBacklogItem item) {
    String workDescription = item.getWorkDescription();
    String subject =
        workDescription == null || workDescription.isBlank()
            ? "Sprint Backlog項目 " + item.getId().value()
            : workDescription;
    return truncate("【" + type.label() + "】" + subject, Notification.TITLE_MAX_LENGTH);
  }

  private static String truncate(String value, int maxLength) {
    if (value.length() <= maxLength) {
      return value;
    }
    // サロゲートペアの途中で切ると不正な文字列になるため、上位サロゲートで終わる場合は1文字手前で切る
    int end = Character.isHighSurrogate(value.charAt(maxLength - 1)) ? maxLength - 1 : maxLength;
    return value.substring(0, end);
  }

  private static <T> T require(@Nullable T value, String name) {
    if (value == null) {
      throw new IllegalArgumentException("Notification " + name + " must not be null");
    }
    return value;
  }
}
