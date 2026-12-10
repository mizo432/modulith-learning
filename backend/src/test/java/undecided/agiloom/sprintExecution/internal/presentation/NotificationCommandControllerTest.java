package undecided.agiloom.sprintExecution.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.sprintExecution.internal.command.SendNotificationCommand;
import undecided.agiloom.sprintExecution.internal.command.SendNotificationCommandService;
import undecided.agiloom.sprintExecution.internal.query.NotificationQueryService;
import undecided.agiloom.sprintExecution.spi.Notification;
import undecided.agiloom.sprintExecution.spi.NotificationType;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("NotificationCommandControllerのテスト（UC-SP-013 通知を送信する）")
class NotificationCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"recipientIds":["8101","8102"],"content":"レビューをお願いします",\
      "notificationType":"MENTION","actorEmployeeId":"8002"}
      """;

  @Mock private SendNotificationCommandService sendNotificationCommandService;
  @Mock private NotificationQueryService notificationQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    NotificationCommandController controller =
        new NotificationCommandController(sendNotificationCommandService, notificationQueryService);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new NotificationExceptionHandler())
            .build();
  }

  private MvcResult post(String sprintId, String itemId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post(
                    "/api/v1/sprints/" + sprintId + "/backlog-items/" + itemId + "/notifications")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private void assertBadRequestWithoutExecution(String body) throws Exception {
    assertProblem(post("1001", "5001", body), 400);
    verifyNoInteractions(sendNotificationCommandService);
  }

  private Notification notification(SnowflakeId id, SnowflakeId recipientId) {
    LocalDateTime now = LocalDateTime.of(2026, 12, 10, 10, 0);
    return Notification.create(
        id,
        recipientId,
        SnowflakeId.of(3000L),
        "【メンション】ログイン画面を作る",
        "レビューをお願いします",
        NotificationType.MENTION,
        false,
        now,
        now,
        null);
  }

  @Test
  @DisplayName("通知を送信したとき、200で登録した通知の一覧を返す（IDは文字列）")
  void shouldSendNotification() throws Exception {
    SnowflakeId first = SnowflakeId.of(7001L);
    SnowflakeId second = SnowflakeId.of(7002L);
    when(sendNotificationCommandService.execute(any())).thenReturn(List.of(first, second));
    when(notificationQueryService.findAllById(List.of(first, second)))
        .thenReturn(
            List.of(
                notification(first, SnowflakeId.of(8101L)),
                notification(second, SnowflakeId.of(8102L))));

    MvcResult result = post("1001", "5001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    String json = result.getResponse().getContentAsString();
    assertThat(json)
        .startsWith("[")
        .contains("\"id\":\"7001\"")
        .contains("\"id\":\"7002\"")
        .contains("\"recipientId\":\"8101\"")
        .contains("\"recipientId\":\"8102\"")
        .contains("\"productId\":\"3000\"")
        .contains("\"title\":\"【メンション】ログイン画面を作る\"")
        .contains("\"content\":\"レビューをお願いします\"")
        .contains("\"notificationType\":\"MENTION\"")
        .contains("\"isRead\":false");
    assertThat(json.indexOf("\"id\":\"7001\"")).isLessThan(json.indexOf("\"id\":\"7002\""));
  }

  @Test
  @DisplayName("通知を送信したとき、パスと本文の値をコマンドに渡す")
  void shouldPassRequestToCommand() throws Exception {
    SnowflakeId first = SnowflakeId.of(7001L);
    when(sendNotificationCommandService.execute(any())).thenReturn(List.of(first));
    when(notificationQueryService.findAllById(List.of(first)))
        .thenReturn(List.of(notification(first, SnowflakeId.of(8101L))));

    post("1001", "5001", VALID_BODY);

    ArgumentCaptor<SendNotificationCommand> captor =
        ArgumentCaptor.forClass(SendNotificationCommand.class);
    verify(sendNotificationCommandService).execute(captor.capture());
    SendNotificationCommand command = captor.getValue();
    assertThat(command.getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.getSprintBacklogItemId()).isEqualTo(SnowflakeId.of(5001L));
    assertThat(command.getRecipientIds())
        .containsExactly(SnowflakeId.of(8101L), SnowflakeId.of(8102L));
    assertThat(command.getContent()).isEqualTo("レビューをお願いします");
    assertThat(command.getNotificationType()).isEqualTo(NotificationType.MENTION);
    assertThat(command.getActorEmployeeId()).isEqualTo(SnowflakeId.of(8002L));
  }

  @Test
  @DisplayName("通知先が未入力・空・空白の要素を含むとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenRecipientsMissing() throws Exception {
    assertBadRequestWithoutExecution(
        "{\"content\":\"c\",\"notificationType\":\"MENTION\",\"actorEmployeeId\":\"8002\"}");
    assertBadRequestWithoutExecution(
        "{\"recipientIds\":[],\"content\":\"c\",\"notificationType\":\"MENTION\","
            + "\"actorEmployeeId\":\"8002\"}");
    assertBadRequestWithoutExecution(
        "{\"recipientIds\":[\"8101\",\" \"],\"content\":\"c\",\"notificationType\":\"MENTION\","
            + "\"actorEmployeeId\":\"8002\"}");
  }

  @Test
  @DisplayName("通知内容が未入力・空白だけのとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenContentMissing() throws Exception {
    assertBadRequestWithoutExecution(
        "{\"recipientIds\":[\"8101\"],\"notificationType\":\"MENTION\",\"actorEmployeeId\":\"8002\"}");
    assertBadRequestWithoutExecution(
        "{\"recipientIds\":[\"8101\"],\"content\":\"   \",\"notificationType\":\"MENTION\","
            + "\"actorEmployeeId\":\"8002\"}");
  }

  @Test
  @DisplayName("通知内容が最大文字数を超えるとき、400のProblem Detailsとなる")
  void shouldReturnBadRequestWhenContentTooLong() throws Exception {
    String tooLong = "a".repeat(Notification.CONTENT_MAX_LENGTH + 1);

    assertBadRequestWithoutExecution(
        "{\"recipientIds\":[\"8101\"],\"content\":\""
            + tooLong
            + "\",\"notificationType\":\"MENTION\",\"actorEmployeeId\":\"8002\"}");
  }

  @Test
  @DisplayName("通知種類が未指定・区分値に無いとき、400のProblem Detailsとなる（UC-SP-013 制約2）")
  void shouldReturnBadRequestWhenTypeMissingOrUnknown() throws Exception {
    assertBadRequestWithoutExecution(
        "{\"recipientIds\":[\"8101\"],\"content\":\"c\",\"actorEmployeeId\":\"8002\"}");
    assertBadRequestWithoutExecution(
        "{\"recipientIds\":[\"8101\"],\"content\":\"c\",\"notificationType\":\"TASK_ASSIGNED\","
            + "\"actorEmployeeId\":\"8002\"}");
  }

  @Test
  @DisplayName("操作者が未入力のとき、400のProblem Detailsとなる")
  void shouldReturnBadRequestWhenActorMissing() throws Exception {
    assertBadRequestWithoutExecution(
        "{\"recipientIds\":[\"8101\"],\"content\":\"c\",\"notificationType\":\"MENTION\"}");
  }

  @Test
  @DisplayName("IDが数値でないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenIdInvalid() throws Exception {
    assertProblem(post("abc", "5001", VALID_BODY), 400);
    assertProblem(post("1001", "abc", VALID_BODY), 400);
    assertProblem(
        post(
            "1001",
            "5001",
            "{\"recipientIds\":[\"abc\"],\"content\":\"c\",\"notificationType\":\"MENTION\","
                + "\"actorEmployeeId\":\"8002\"}"),
        400);
    verifyNoInteractions(sendNotificationCommandService);
  }

  @Test
  @DisplayName("サービスが入力不正（IllegalArgumentException）としたとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenIllegalArgument() throws Exception {
    when(sendNotificationCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("content must not be blank"));

    assertProblem(post("1001", "5001", VALID_BODY), 400);
  }

  @Test
  @DisplayName("スプリントや項目が存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFound() throws Exception {
    when(sendNotificationCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint Backlog item not found: 5001"));

    MvcResult result = post("1001", "5001", VALID_BODY);

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString()).contains("5001");
  }
}
