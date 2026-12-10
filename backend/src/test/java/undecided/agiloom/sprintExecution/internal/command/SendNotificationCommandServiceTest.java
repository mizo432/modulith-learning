package undecided.agiloom.sprintExecution.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.sprintExecution.internal.NotificationRepository;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Notification;
import undecided.agiloom.sprintExecution.spi.NotificationSent;
import undecided.agiloom.sprintExecution.spi.NotificationType;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("通知送信コマンドサービスの単体テスト（UC-SP-013）")
class SendNotificationCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(3000L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId RECIPIENT_1 = SnowflakeId.of(8101L);
  private static final SnowflakeId RECIPIENT_2 = SnowflakeId.of(8102L);
  private static final SnowflakeId SENDER_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId NOTIFICATION_1 = SnowflakeId.of(7001L);
  private static final SnowflakeId NOTIFICATION_2 = SnowflakeId.of(7002L);
  private static final String WORK_DESCRIPTION = "ログイン画面を作る";
  private static final String CONTENT = "レビューをお願いします";
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime DELETED_AT = LocalDateTime.of(2026, 12, 5, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 10, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintRepository sprintRepository;
  @Mock private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Mock private NotificationRepository notificationRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private SendNotificationCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new SendNotificationCommandService(
            sprintRepository,
            sprintBacklogItemRepository,
            notificationRepository,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private Sprint sprint(@Nullable LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(PRODUCT_ID)
        .sprintNumber(1)
        .title("Sprint 1")
        .status(SprintStatus.ACTIVE)
        .teamId(SnowflakeId.of(2000L))
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .deletedAt(deletedAt)
        .build();
  }

  private SprintBacklogItem item(
      SnowflakeId sprintId, @Nullable String workDescription, @Nullable LocalDateTime deletedAt) {
    return SprintBacklogItem.create(
        ITEM_ID,
        sprintId,
        SnowflakeId.of(6001L),
        workDescription,
        TaskStatus.TODO,
        null,
        CREATED_AT,
        CREATED_AT,
        deletedAt);
  }

  private SendNotificationCommand.SendNotificationCommandBuilder validCommand() {
    return SendNotificationCommand.builder()
        .sprintId(SPRINT_ID)
        .sprintBacklogItemId(ITEM_ID)
        .recipientIds(List.of(RECIPIENT_1))
        .content(CONTENT)
        .notificationType(NotificationType.MENTION)
        .actorEmployeeId(SENDER_ID);
  }

  private void givenSendable(@Nullable String workDescription) {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(SPRINT_ID, workDescription, null)));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NOTIFICATION_1, NOTIFICATION_2);
    when(notificationRepository.save(any(Notification.class))).thenAnswer(i -> i.getArgument(0));
  }

  private List<Notification> capturedSavedNotifications(int count) {
    ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
    verify(notificationRepository, times(count)).save(captor.capture());
    return captor.getAllValues();
  }

  private List<NotificationSent> capturedEvents(int count) {
    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher, times(count)).publishEvent(captor.capture());
    List<NotificationSent> events = new ArrayList<>();
    for (Object event : captor.getAllValues()) {
      assertThat(event).isInstanceOf(NotificationSent.class);
      events.add((NotificationSent) event);
    }
    return events;
  }

  private void assertNothingSent() {
    verify(notificationRepository, never()).save(any(Notification.class));
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("通知を送信したとき、スプリントのプロダクト・未読・Clock由来の日時で通知を保存し、採番したIDを返す")
  void shouldRegisterNotification() {
    givenSendable(WORK_DESCRIPTION);

    List<SnowflakeId> ids = service.execute(validCommand().build());

    assertThat(ids).containsExactly(NOTIFICATION_1);
    Notification saved = capturedSavedNotifications(1).get(0);
    assertThat(saved.getId()).isEqualTo(NOTIFICATION_1);
    assertThat(saved.getRecipientId()).isEqualTo(RECIPIENT_1);
    assertThat(saved.getProductId()).isEqualTo(PRODUCT_ID);
    assertThat(saved.getContent()).isEqualTo(CONTENT);
    assertThat(saved.getType()).isEqualTo(NotificationType.MENTION);
    assertThat(saved.getIsRead()).isFalse();
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getDeletedAt()).isNull();
  }

  @Test
  @DisplayName("通知を送信したとき、タイトルは「【種別ラベル】作業内容」になる")
  void shouldGenerateTitleFromTypeLabelAndWorkDescription() {
    givenSendable(WORK_DESCRIPTION);

    service.execute(validCommand().notificationType(NotificationType.AWAITING_DECISION).build());

    assertThat(capturedSavedNotifications(1).get(0).getTitle())
        .isEqualTo("【判断待ち】ログイン画面を作る");
  }

  @Test
  @DisplayName("作業内容が未設定・空白のとき、タイトルは「【種別ラベル】Sprint Backlog項目 ID」になる")
  void shouldGenerateTitleWithItemIdWhenWorkDescriptionMissing() {
    givenSendable(null);
    service.execute(validCommand().notificationType(NotificationType.ASSIGNEE_CHANGE).build());
    assertThat(capturedSavedNotifications(1).get(0).getTitle())
        .isEqualTo("【担当変更】Sprint Backlog項目 5001");
  }

  @Test
  @DisplayName("作業内容が空白だけのとき、タイトルは「【種別ラベル】Sprint Backlog項目 ID」になる")
  void shouldGenerateTitleWithItemIdWhenWorkDescriptionBlank() {
    givenSendable("   ");
    service.execute(validCommand().notificationType(NotificationType.DUE_DATE).build());
    assertThat(capturedSavedNotifications(1).get(0).getTitle())
        .isEqualTo("【期限】Sprint Backlog項目 5001");
  }

  @Test
  @DisplayName("作業内容が長いとき、タイトルはタイトルの最大文字数に切り詰める")
  void shouldTruncateTitleToMaxLength() {
    givenSendable("a".repeat(SprintBacklogItem.WORK_DESCRIPTION_MAX_LENGTH));

    service.execute(validCommand().notificationType(NotificationType.DUE_DATE).build());

    String title = capturedSavedNotifications(1).get(0).getTitle();
    assertThat(title).hasSize(Notification.TITLE_MAX_LENGTH).startsWith("【期限】a");
  }

  @Test
  @DisplayName("通知先が複数のとき、通知先ごとに通知を保存し、重複は1件にまとめて指定順にIDを返す")
  void shouldRegisterPerRecipientWithoutDuplicates() {
    givenSendable(WORK_DESCRIPTION);

    List<SnowflakeId> ids =
        service.execute(
            validCommand().recipientIds(List.of(RECIPIENT_1, RECIPIENT_2, RECIPIENT_1)).build());

    assertThat(ids).containsExactly(NOTIFICATION_1, NOTIFICATION_2);
    List<Notification> saved = capturedSavedNotifications(2);
    assertThat(saved).extracting(Notification::getId).containsExactly(NOTIFICATION_1, NOTIFICATION_2);
    assertThat(saved)
        .extracting(Notification::getRecipientId)
        .containsExactly(RECIPIENT_1, RECIPIENT_2);
    assertThat(saved).extracting(Notification::getProductId).containsOnly(PRODUCT_ID);
  }

  @Test
  @DisplayName("通知を送信したとき、保存した通知ごとにNotificationSent（EVT-SP-011）を発行する")
  void shouldPublishNotificationSentPerNotification() {
    givenSendable(WORK_DESCRIPTION);

    service.execute(validCommand().recipientIds(List.of(RECIPIENT_1, RECIPIENT_2)).build());

    List<NotificationSent> events = capturedEvents(2);
    assertThat(events)
        .extracting(NotificationSent::notificationId)
        .containsExactly(NOTIFICATION_1, NOTIFICATION_2);
    assertThat(events)
        .extracting(NotificationSent::recipientId)
        .containsExactly(RECIPIENT_1, RECIPIENT_2);
    NotificationSent first = events.get(0);
    assertThat(first.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(first.sprintBacklogItemId()).isEqualTo(ITEM_ID);
    assertThat(first.title()).isEqualTo("【メンション】ログイン画面を作る");
    assertThat(first.content()).isEqualTo(CONTENT);
    assertThat(first.type()).isEqualTo(NotificationType.MENTION);
    assertThat(first.senderId()).isEqualTo(SENDER_ID);
    assertThat(first.occurredAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("通知内容が最大文字数ちょうどのとき、送信できる")
  void shouldAcceptMaxLengthContent() {
    givenSendable(WORK_DESCRIPTION);

    service.execute(validCommand().content("a".repeat(Notification.CONTENT_MAX_LENGTH)).build());

    assertThat(capturedSavedNotifications(1).get(0).getContent())
        .hasSize(Notification.CONTENT_MAX_LENGTH);
  }

  @Test
  @DisplayName("通知内容が最大文字数を超えるとき、IllegalArgumentExceptionとなり保存もイベント発行もしない")
  void shouldRejectTooLongContent() {
    givenSendable(WORK_DESCRIPTION);

    assertThatThrownBy(
            () ->
                service.execute(
                    validCommand()
                        .content("a".repeat(Notification.CONTENT_MAX_LENGTH + 1))
                        .build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSent();
  }

  @Test
  @DisplayName("通知内容が未入力・空文字・空白だけのとき、IllegalArgumentExceptionとなる（UC-SP-013 代替フロー4a）")
  void shouldRejectMissingContent() {
    givenSendable(WORK_DESCRIPTION);

    assertThatThrownBy(() -> service.execute(validCommand().content(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().content("").build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().content(" \t\n").build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSent();
  }

  @Test
  @DisplayName("通知先が未指定・空・未指定の要素を含むとき、IllegalArgumentExceptionとなる（UC-SP-013 代替フロー4a）")
  void shouldRejectMissingRecipients() {
    givenSendable(WORK_DESCRIPTION);

    assertThatThrownBy(() -> service.execute(validCommand().recipientIds(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().recipientIds(List.of()).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                service.execute(
                    validCommand().recipientIds(Arrays.asList(RECIPIENT_1, null)).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSent();
  }

  @Test
  @DisplayName("必須項目（スプリント・項目・通知種類・操作者）が未指定のとき、IllegalArgumentExceptionとなる")
  void shouldRejectMissingRequired() {
    givenSendable(WORK_DESCRIPTION);

    assertThatThrownBy(() -> service.execute(validCommand().sprintId(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().sprintBacklogItemId(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().notificationType(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().actorEmployeeId(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSent();
  }

  @Test
  @DisplayName("スプリントが存在しない・論理削除済みのとき、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundWhenSprintMissingOrDeleted() {
    givenSendable(WORK_DESCRIPTION);
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("1001");

    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(DELETED_AT)));
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSent();
  }

  @Test
  @DisplayName("項目が存在しない・論理削除済み・別スプリント所属のとき、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundWhenItemInvalid() {
    givenSendable(WORK_DESCRIPTION);
    when(sprintBacklogItemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("5001");

    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(SPRINT_ID, WORK_DESCRIPTION, DELETED_AT)));
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);

    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(OTHER_SPRINT_ID, WORK_DESCRIPTION, null)));
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSent();
  }
}
