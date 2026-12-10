package undecided.agiloom.sprintExecution.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.sprintExecution.internal.command.RecordDailyScrumCommand;
import undecided.agiloom.sprintExecution.internal.command.RecordDailyScrumCommandService;
import undecided.agiloom.sprintExecution.internal.query.DailyScrumQueryService;
import undecided.agiloom.sprintExecution.spi.DailyScrum;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("DailyScrumCommandControllerのテスト（UC-SP-016 デイリースクラムを記録する）")
class DailyScrumCommandControllerTest {

  private static final String VALID_BODY =
      """
      {"yesterdayWork":"ログインAPIを実装した","todayWork":"ログイン画面を実装する",\
      "blockers":"テスト環境が不安定","goalStatus":"順調",\
      "planAdjustment":"画面を優先する","actorEmployeeId":"8002"}
      """;

  @Mock private RecordDailyScrumCommandService recordDailyScrumCommandService;
  @Mock private DailyScrumQueryService dailyScrumQueryService;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    DailyScrumCommandController controller =
        new DailyScrumCommandController(recordDailyScrumCommandService, dailyScrumQueryService);
    mockMvc =
        MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new DailyScrumExceptionHandler())
            .build();
  }

  private MvcResult post(String sprintId, String body) throws Exception {
    return mockMvc
        .perform(
            MockMvcRequestBuilders.post("/api/v1/sprints/" + sprintId + "/daily-scrums")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
        .andReturn();
  }

  private void assertProblem(MvcResult result, int status) {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  private DailyScrum dailyScrum(SnowflakeId id) {
    LocalDateTime now = LocalDateTime.of(2026, 12, 9, 10, 0);
    return DailyScrum.builder()
        .id(id)
        .sprintId(SnowflakeId.of(1001L))
        .teamMemberId(SnowflakeId.of(8002L))
        .scrumDate(LocalDate.of(2026, 12, 9))
        .yesterdayWork("ログインAPIを実装した")
        .todayWork("ログイン画面を実装する")
        .blockers("テスト環境が不安定")
        .goalStatus("順調")
        .planAdjustment("画面を優先する")
        .version(0L)
        .createdAt(now)
        .updatedAt(now)
        .build();
  }

  @Test
  @DisplayName("デイリースクラムを記録したとき、200で記録内容を返し（IDは文字列）、本文の内容でコマンドを実行する")
  void shouldRecordDailyScrum() throws Exception {
    SnowflakeId id = SnowflakeId.of(6001L);
    when(recordDailyScrumCommandService.execute(any())).thenReturn(id);
    when(dailyScrumQueryService.findById(id)).thenReturn(Optional.of(dailyScrum(id)));

    MvcResult result = post("1001", VALID_BODY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"id\":\"6001\"")
        .contains("\"sprintId\":\"1001\"")
        .contains("\"teamMemberId\":\"8002\"")
        .contains("\"scrumDate\":\"2026-12-09\"")
        .contains("\"yesterdayWork\":\"ログインAPIを実装した\"")
        .contains("\"todayWork\":\"ログイン画面を実装する\"")
        .contains("\"blockers\":\"テスト環境が不安定\"")
        .contains("\"goalStatus\":\"順調\"")
        .contains("\"planAdjustment\":\"画面を優先する\"");
    ArgumentCaptor<RecordDailyScrumCommand> captor =
        ArgumentCaptor.forClass(RecordDailyScrumCommand.class);
    verify(recordDailyScrumCommandService).execute(captor.capture());
    RecordDailyScrumCommand command = captor.getValue();
    assertThat(command.getSprintId()).isEqualTo(SnowflakeId.of(1001L));
    assertThat(command.getYesterdayWork()).isEqualTo("ログインAPIを実装した");
    assertThat(command.getTodayWork()).isEqualTo("ログイン画面を実装する");
    assertThat(command.getBlockers()).isEqualTo("テスト環境が不安定");
    assertThat(command.getGoalStatus()).isEqualTo("順調");
    assertThat(command.getPlanAdjustment()).isEqualTo("画面を優先する");
    assertThat(command.getActorEmployeeId()).isEqualTo(SnowflakeId.of(8002L));
  }

  @Test
  @DisplayName("任意項目を省略したとき、任意項目がnullのコマンドとなり記録できる")
  void shouldRecordWithOnlyRequired() throws Exception {
    SnowflakeId id = SnowflakeId.of(6001L);
    when(recordDailyScrumCommandService.execute(any())).thenReturn(id);
    when(dailyScrumQueryService.findById(id)).thenReturn(Optional.of(dailyScrum(id)));

    MvcResult result = post("1001", "{\"goalStatus\":\"順調\",\"actorEmployeeId\":\"8002\"}");

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    ArgumentCaptor<RecordDailyScrumCommand> captor =
        ArgumentCaptor.forClass(RecordDailyScrumCommand.class);
    verify(recordDailyScrumCommandService).execute(captor.capture());
    RecordDailyScrumCommand command = captor.getValue();
    assertThat(command.getGoalStatus()).isEqualTo("順調");
    assertThat(command.getYesterdayWork()).isNull();
    assertThat(command.getTodayWork()).isNull();
    assertThat(command.getBlockers()).isNull();
    assertThat(command.getPlanAdjustment()).isNull();
  }

  @Test
  @DisplayName("状況が未入力・空白のみ、または記録者が未入力のとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenRequiredMissing() throws Exception {
    assertProblem(post("1001", "{\"blockers\":\"b\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(post("1001", "{\"goalStatus\":\"\",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(post("1001", "{\"goalStatus\":\" \",\"actorEmployeeId\":\"8002\"}"), 400);
    assertProblem(post("1001", "{\"goalStatus\":\"順調\"}"), 400);
    verifyNoInteractions(recordDailyScrumCommandService);
  }

  @Test
  @DisplayName("状況が最大文字数を超えるとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenGoalStatusTooLong() throws Exception {
    String tooLong = "a".repeat(DailyScrum.GOAL_STATUS_MAX_LENGTH + 1);

    assertProblem(
        post("1001", "{\"goalStatus\":\"" + tooLong + "\",\"actorEmployeeId\":\"8002\"}"), 400);
    verifyNoInteractions(recordDailyScrumCommandService);
  }

  @Test
  @DisplayName("任意項目が最大文字数を超えるとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenOptionalTooLong() throws Exception {
    assertProblem(postWith("blockers", DailyScrum.BLOCKERS_MAX_LENGTH + 1), 400);
    assertProblem(postWith("planAdjustment", DailyScrum.PLAN_ADJUSTMENT_MAX_LENGTH + 1), 400);
    assertProblem(postWith("yesterdayWork", DailyScrum.YESTERDAY_WORK_MAX_LENGTH + 1), 400);
    assertProblem(postWith("todayWork", DailyScrum.TODAY_WORK_MAX_LENGTH + 1), 400);
    verifyNoInteractions(recordDailyScrumCommandService);
  }

  private MvcResult postWith(String field, int length) throws Exception {
    return post(
        "1001",
        "{\"goalStatus\":\"順調\",\"actorEmployeeId\":\"8002\",\""
            + field
            + "\":\""
            + "x".repeat(length)
            + "\"}");
  }

  @Test
  @DisplayName("IDが数値でないとき、400のProblem Detailsとなりコマンドは実行されない")
  void shouldReturnBadRequestWhenIdInvalid() throws Exception {
    assertProblem(post("abc", VALID_BODY), 400);
    assertProblem(post("1001", "{\"goalStatus\":\"順調\",\"actorEmployeeId\":\"x\"}"), 400);
    verifyNoInteractions(recordDailyScrumCommandService);
  }

  @Test
  @DisplayName("本文が読み取れないとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestWhenBodyMalformed() throws Exception {
    assertProblem(post("1001", "{"), 400);
    verifyNoInteractions(recordDailyScrumCommandService);
  }

  @Test
  @DisplayName("サービスが入力不正と判定したとき、400のProblem Detailsを返す")
  void shouldReturnBadRequestOnIllegalArgument() throws Exception {
    when(recordDailyScrumCommandService.execute(any()))
        .thenThrow(new IllegalArgumentException("DailyScrum goalStatus must not be empty"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 400);
    assertThat(result.getResponse().getContentAsString())
        .contains("DailyScrum goalStatus must not be empty");
  }

  @Test
  @DisplayName("スプリントが存在しないとき、404のProblem Detailsを返す")
  void shouldReturnNotFound() throws Exception {
    when(recordDailyScrumCommandService.execute(any()))
        .thenThrow(new EntityNotFoundException("Sprint not found: 1001"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 404);
    assertThat(result.getResponse().getContentAsString()).contains("Sprint not found: 1001");
  }

  @Test
  @DisplayName("同じ日付の記録が既にあるとき、409のProblem Detailsを返す")
  void shouldReturnConflictOnDuplicateDate() throws Exception {
    when(recordDailyScrumCommandService.execute(any()))
        .thenThrow(new IllegalStateException("Daily scrum already recorded: 2026-12-09"));

    MvcResult result = post("1001", VALID_BODY);

    assertProblem(result, 409);
    assertThat(result.getResponse().getContentAsString())
        .contains("Daily scrum already recorded: 2026-12-09");
  }

  @Test
  @DisplayName("同時記録で一意制約に違反したとき、409のProblem Detailsを返す")
  void shouldReturnConflictOnUniqueViolation() throws Exception {
    when(recordDailyScrumCommandService.execute(any()))
        .thenThrow(new DataIntegrityViolationException("uk_daily_scrums_sprint_date"));

    assertProblem(post("1001", VALID_BODY), 409);
  }
}
