package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.sprintExecution.internal.command.SendNotificationCommand;
import undecided.agiloom.sprintExecution.internal.command.SendNotificationCommandService;
import undecided.agiloom.sprintExecution.internal.query.NotificationQueryService;
import undecided.agiloom.sprintExecution.spi.Notification;
import undecided.agiloom.sprintExecution.spi.NotificationSent;
import undecided.agiloom.sprintExecution.spi.NotificationType;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, SendNotificationMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("通知送信の統合テスト（UC-SP-013）")
class SendNotificationMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    NotificationEventRecorder notificationEventRecorder() {
      return new NotificationEventRecorder();
    }
  }

  static class NotificationEventRecorder {
    @EventListener
    void on(NotificationSent event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final SnowflakeId SENDER_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId RECIPIENT_1 = SnowflakeId.of(8101L);
  private static final SnowflakeId RECIPIENT_2 = SnowflakeId.of(8102L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 10, 0);

  @Autowired private SendNotificationCommandService sendNotificationCommandService;
  @Autowired private NotificationQueryService notificationQueryService;
  @Autowired private NotificationRepository notificationRepository;
  @Autowired private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private EntityManager entityManager;

  private long nextId = 970_000L;

  @BeforeEach
  void setUp() {
    notificationRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private Sprint createSprint() {
    long raw = nextId++;
    return sprintRepository.save(
        Sprint.builder()
            .id(SnowflakeId.of(raw))
            .productId(SnowflakeId.of(raw + 500_000L))
            .sprintNumber(1)
            .title("Sprint 1")
            .status(SprintStatus.ACTIVE)
            .teamId(SnowflakeId.of(2000L))
            .createdAt(NOW)
            .updatedAt(NOW)
            .build());
  }

  private SnowflakeId createItem(SnowflakeId sprintId) {
    long raw = nextId++;
    SnowflakeId id = SnowflakeId.of(raw);
    sprintBacklogItemRepository.save(
        SprintBacklogItem.create(
            id,
            sprintId,
            SnowflakeId.of(raw + 500_000L),
            "作業 " + raw,
            TaskStatus.TODO,
            null,
            NOW,
            NOW,
            null));
    return id;
  }

  private SendNotificationCommand send(SnowflakeId sprintId, SnowflakeId itemId) {
    return SendNotificationCommand.builder()
        .sprintId(sprintId)
        .sprintBacklogItemId(itemId)
        .recipientIds(List.of(RECIPIENT_1, RECIPIENT_2))
        .content("レビューをお願いします")
        .notificationType(NotificationType.AWAITING_DECISION)
        .actorEmployeeId(SENDER_ID)
        .build();
  }

  @Test
  @DisplayName("通知を送信したとき、通知先ごとに未読・version 0・スプリントのプロダクトでDBに保存される")
  void shouldPersistNotifications() {
    Sprint sprint = createSprint();
    SnowflakeId itemId = createItem(sprint.getId());

    List<SnowflakeId> ids = sendNotificationCommandService.execute(send(sprint.getId(), itemId));
    entityManager.flush();
    entityManager.clear();

    List<Notification> found = notificationQueryService.findAllById(ids);
    assertThat(found).hasSize(2);
    assertThat(found).extracting(Notification::getId).containsExactlyElementsOf(ids);
    assertThat(found)
        .extracting(Notification::getRecipientId)
        .containsExactly(RECIPIENT_1, RECIPIENT_2);
    for (Notification notification : found) {
      assertThat(notification.getProductId()).isEqualTo(sprint.getProductId());
      assertThat(notification.getTitle()).isEqualTo("【判断待ち】作業 " + itemId.value());
      assertThat(notification.getContent()).isEqualTo("レビューをお願いします");
      assertThat(notification.getType()).isEqualTo(NotificationType.AWAITING_DECISION);
      assertThat(notification.getIsRead()).isFalse();
      assertThat(notification.getVersion()).isZero();
      assertThat(notification.getUpdatedAt()).isEqualTo(notification.getCreatedAt());
      assertThat(notification.getDeletedAt()).isNull();
    }
  }

  @Test
  @DisplayName("通知を送信したとき、保存した通知ごとにNotificationSentイベントが発行される")
  void shouldPublishNotificationSent() {
    Sprint sprint = createSprint();
    SnowflakeId itemId = createItem(sprint.getId());

    List<SnowflakeId> ids = sendNotificationCommandService.execute(send(sprint.getId(), itemId));

    assertThat(RECORDED_EVENTS).hasSize(2).allMatch(NotificationSent.class::isInstance);
    List<NotificationSent> events =
        RECORDED_EVENTS.stream().map(NotificationSent.class::cast).toList();
    assertThat(events).extracting(NotificationSent::notificationId).containsExactlyElementsOf(ids);
    assertThat(events)
        .extracting(NotificationSent::recipientId)
        .containsExactly(RECIPIENT_1, RECIPIENT_2);
    assertThat(events).extracting(NotificationSent::senderId).containsOnly(SENDER_ID);
    assertThat(events).extracting(NotificationSent::sprintBacklogItemId).containsOnly(itemId);
  }

  @Test
  @DisplayName("参照サービスは指定したIDの順序で通知を返す")
  void shouldFindAllInRequestedOrder() {
    Sprint sprint = createSprint();
    SnowflakeId itemId = createItem(sprint.getId());
    List<SnowflakeId> ids = sendNotificationCommandService.execute(send(sprint.getId(), itemId));
    entityManager.flush();
    entityManager.clear();

    List<SnowflakeId> reversed = List.of(ids.get(1), ids.get(0));
    List<Notification> found = notificationQueryService.findAllById(reversed);

    assertThat(found).extracting(Notification::getId).containsExactlyElementsOf(reversed);
  }

  @Test
  @DisplayName("項目が別スプリントに所属するとき、EntityNotFoundExceptionとなり保存もイベント発行もされない")
  void shouldRejectItemOfOtherSprint() {
    Sprint sprint = createSprint();
    Sprint otherSprint = createSprint();
    SnowflakeId otherItemId = createItem(otherSprint.getId());

    assertThatThrownBy(
            () -> sendNotificationCommandService.execute(send(sprint.getId(), otherItemId)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(notificationRepository.count()).isZero();
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
