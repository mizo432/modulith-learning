package undecided.notification.internal;

import org.jspecify.annotations.Nullable;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalDateTime;
import java.util.Set;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import undecided.agiloom.requirementBacklog.spi.BacklogItemCommentAdded;
import undecided.agiloom.requirementBacklog.spi.BacklogItemCommentDeleted;
import undecided.agiloom.requirementBacklog.spi.MentionNotificationSent;
import undecided.notification.spi.NotificationEntity;
import undecided.notification.spi.NotificationType;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * コメントイベントのリスナー。
 *
 * <p>requirementBacklog領域から発行されるコメント追加・削除イベントを受信し、
 * コメント参加者（操作者除く）に対して通知レコードを作成し、メールを送信します。
 */
@Component
public class BacklogItemCommentEventListener {

  private final NotificationEntityRepository notificationRepository;
  private final NotificationCommentParticipantSubsetRepository commentParticipantSubsetRepository;
  private final EmailNotificationService emailNotificationService;
  private final NotificationEmployeeEmailSubsetRepository emailSubsetRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final Clock clock;

  public BacklogItemCommentEventListener(
      NotificationEntityRepository notificationRepository,
      NotificationCommentParticipantSubsetRepository commentParticipantSubsetRepository,
      EmailNotificationService emailNotificationService,
      NotificationEmployeeEmailSubsetRepository emailSubsetRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      Clock clock) {
    this.notificationRepository = notificationRepository;
    this.commentParticipantSubsetRepository = commentParticipantSubsetRepository;
    this.emailNotificationService = emailNotificationService;
    this.emailSubsetRepository = emailSubsetRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.clock = clock;
  }

  /**
   * コメント追加イベントを受信して通知を作成します。
   *
   * @param event コメント追加イベント
   */
  @ApplicationModuleListener
  public void onCommentAdded(BacklogItemCommentAdded event) {
    NotificationType type = NotificationType.COMMENT_ADDED;
    createNotificationsForParticipants(
        event.backlogItemId(),
        event.commentId(),
        event.authorEmployeeId(),
        event.authorName(),
        type);
  }

  /**
   * コメント削除イベントを受信して通知を作成します。
   *
   * @param event コメント削除イベント
   */
  @ApplicationModuleListener
  public void onCommentDeleted(BacklogItemCommentDeleted event) {
    NotificationType type = NotificationType.COMMENT_DELETED;
    createNotificationsForParticipants(
        event.backlogItemId(),
        event.commentId(),
        event.actorEmployeeId(),
        null,
        type);
  }

  /**
   * メンション通知イベントを受信して通知を作成します。
   *
   * <p>メンション先（投稿者除く）に対して通知レコードを作成し、メールアドレスが連携済みの宛先にはメールを送信します。
   *
   * @param event メンション通知イベント
   */
  @ApplicationModuleListener
  public void onMentionNotificationSent(MentionNotificationSent event) {
    String title = "メンションされました";
    String content =
        event.authorName() != null && !event.authorName().isEmpty()
            ? event.authorName() + "さんがあなたをメンションしました"
            : "メンションされました";

    for (SnowflakeId recipientId : event.mentionedEmployeeIds()) {
      // 投稿者自身には通知しない
      if (recipientId.equals(event.authorEmployeeId())) {
        continue;
      }
      String email =
          emailSubsetRepository
              .findById(recipientId)
              .map(NotificationEmployeeEmailSubset::getEmail)
              .orElse(null);
      saveNotificationAndEmail(
          recipientId,
          email,
          event.backlogItemId(),
          event.commentId(),
          NotificationType.MENTION,
          title,
          content);
    }
  }

  /**
   * 通知タイプを取得します。
   *
   * @param isAdded 追加イベントかどうか
   * @return 通知タイプ
   */
  public NotificationType getNotificationType(boolean isAdded) {
    return isAdded ? NotificationType.COMMENT_ADDED : NotificationType.COMMENT_DELETED;
  }

  /**
   * コメント参加者（操作者除く）に対して通知レコードを作成し、メールを送信します。
   *
   * @param backlogItemId バックログアイテムID
   * @param commentId コメントID
   * @param actorEmployeeId 操作者ID（通知から除外）
   * @param authorName コメント投稿者名（nullの場合「コメント」を使用）
   * @param type 通知タイプ
   */
  private void createNotificationsForParticipants(
      SnowflakeId backlogItemId,
      SnowflakeId commentId,
      SnowflakeId actorEmployeeId,
      @Nullable String authorName,
      NotificationType type) {

    Set<NotificationCommentParticipantSubset> participants =
        commentParticipantSubsetRepository.findByBacklogItemId(backlogItemId);

    String title = buildTitle(type);
    String content = buildContent(type, authorName);

    for (NotificationCommentParticipantSubset participant : participants) {
      // 操作者自身には通知しない
      if (participant.getEmployeeId().equals(actorEmployeeId)) {
        continue;
      }

      saveNotificationAndEmail(
          participant.getEmployeeId(),
          participant.getEmployeeEmail(),
          backlogItemId,
          commentId,
          type,
          title,
          content);
    }
  }

  /**
   * 通知レコードを作成して保存し、メールアドレスがあればメールを送信します。
   *
   * @param recipientId 通知先の従業員ID
   * @param employeeEmail 通知先のメールアドレス（nullまたは空の場合はメールを送信しない）
   * @param backlogItemId バックログアイテムID
   * @param commentId コメントID
   * @param type 通知タイプ
   * @param title 通知タイトル
   * @param content 通知本文
   */
  private void saveNotificationAndEmail(
      SnowflakeId recipientId,
      @Nullable String employeeEmail,
      SnowflakeId backlogItemId,
      SnowflakeId commentId,
      NotificationType type,
      String title,
      String content) {
    LocalDateTime now = LocalDateTime.now(clock);
    NotificationEntity notification =
        NotificationEntity.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .recipientId(recipientId)
            .backlogItemId(backlogItemId)
            .commentId(commentId)
            .title(title)
            .content(content)
            .type(type)
            .createdAt(now)
            .updatedAt(now)
            .build();

    notificationRepository.save(notification);

    // メール送信は非同期で、失敗しても通知レコードは残す
    if (employeeEmail != null && !employeeEmail.isEmpty()) {
      emailNotificationService.sendAsync(employeeEmail, title, content);
    }
  }

  private String buildTitle(NotificationType type) {
    return type == NotificationType.COMMENT_ADDED
        ? "コメントが追加されました"
        : "コメントが削除されました";
  }

  private String buildContent(NotificationType type, @Nullable String authorName) {
    String action = type == NotificationType.COMMENT_ADDED ? "追加" : "削除";
    if (authorName != null && !authorName.isEmpty()) {
      return authorName + "がコメントを" + action + "しました";
    }
    return "コメントが" + action + "されました";
  }
}
