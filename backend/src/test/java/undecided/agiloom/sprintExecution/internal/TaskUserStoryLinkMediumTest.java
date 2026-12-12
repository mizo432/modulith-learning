package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.sprintExecution.internal.command.RegisterUrgentTaskCommand;
import undecided.agiloom.sprintExecution.internal.command.RegisterUrgentTaskCommandService;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.agiloom.sprintExecution.spi.TaskUserStoryLinked;
import undecided.agiloom.sprintExecution.spi.TaskUserStoryUnlinked;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * タスクと User Story の関連（UC-SP-023）の統合テスト。
 *
 * <p>入口は本番と同じ HTTP（PUT・DELETE {@code /api/v1/sprints/{sprintId}/tasks/{taskId}/user-story}）とし、
 * 保存結果は永続化コンテキストを書き出して空にしてから DB の値で確かめる。User Story ID には、同じスプリントの Sprint
 * Backlog項目が持つ backlogItemId を使う。
 *
 * <p>DB から読み込んだ未設定の SnowflakeId は null ではなく SnowflakeId.EMPTY に復元される（SnowflakeIdConverter）。各ケースは
 * 登録・関連付けの後に永続化コンテキストを空にし、DB から復元したタスクに対して操作する。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TaskUserStoryLinkMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("タスクとUser Storyの関連の統合テスト（UC-SP-023）")
class TaskUserStoryLinkMediumTest {

  static final List<Object> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    TaskUserStoryLinkEventRecorder taskUserStoryLinkEventRecorder() {
      return new TaskUserStoryLinkEventRecorder();
    }
  }

  static class TaskUserStoryLinkEventRecorder {
    @EventListener
    void on(TaskUserStoryLinked event) {
      RECORDED_EVENTS.add(event);
    }

    @EventListener
    void on(TaskUserStoryUnlinked event) {
      RECORDED_EVENTS.add(event);
    }
  }

  private static final LocalDateTime BASE = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);

  @Autowired private WebApplicationContext webApplicationContext;
  @Autowired private RegisterUrgentTaskCommandService registerUrgentTaskCommandService;
  @Autowired private TaskRepository taskRepository;
  @Autowired private TaskAssignmentRepository taskAssignmentRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Autowired private EntityManager entityManager;

  private MockMvc mockMvc;
  private long nextId = 1_080_000L;

  @BeforeEach
  void setUp() {
    mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    taskAssignmentRepository.deleteAll();
    taskRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private SnowflakeId newId() {
    return SnowflakeId.of(nextId++);
  }

  private SnowflakeId createSprint() {
    SnowflakeId id = newId();
    sprintRepository.save(
        Sprint.builder()
            .id(id)
            .productId(SnowflakeId.of(id.value() + 500_000L))
            .sprintNumber(1)
            .title("Sprint 1")
            .status(SprintStatus.ACTIVE)
            .teamId(SnowflakeId.of(2000L))
            .createdAt(BASE)
            .updatedAt(BASE)
            .build());
    return id;
  }

  /** スプリントに Sprint Backlog項目を作り、その User Story ID（backlogItemId）を返す。 */
  private SnowflakeId createUserStoryInSprint(
      SnowflakeId sprintId, @Nullable LocalDateTime deletedAt) {
    SnowflakeId backlogItemId = newId();
    sprintBacklogItemRepository.save(
        SprintBacklogItem.create(
            newId(), sprintId, backlogItemId, "作業", TaskStatus.TODO, null, BASE, BASE, deletedAt));
    return backlogItemId;
  }

  /** 本番の登録経路（UC-SP-020）でタスクを登録し、DB へ書き出して永続化コンテキストを空にする。 */
  private SnowflakeId registerTask(SnowflakeId sprintId) {
    SnowflakeId id =
        registerUrgentTaskCommandService.execute(
            RegisterUrgentTaskCommand.builder()
                .sprintId(sprintId)
                .title("本番障害の対応")
                .actorEmployeeId(ACTOR_ID)
                .build());
    flushAndClear();
    return id;
  }

  private void flushAndClear() {
    entityManager.flush();
    entityManager.clear();
  }

  private static String path(SnowflakeId sprintId, SnowflakeId taskId) {
    return "/api/v1/sprints/" + sprintId.value() + "/tasks/" + taskId.value() + "/user-story";
  }

  private MvcResult link(SnowflakeId sprintId, SnowflakeId taskId, SnowflakeId backlogItemId)
      throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                put(path(sprintId, taskId))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        "{\"backlogItemId\":\""
                            + backlogItemId.value()
                            + "\",\"actorEmployeeId\":\""
                            + ACTOR_ID.value()
                            + "\"}"))
            .andReturn();
    flushAndClear();
    return result;
  }

  private MvcResult unlink(SnowflakeId sprintId, SnowflakeId taskId) throws Exception {
    MvcResult result =
        mockMvc
            .perform(
                delete(path(sprintId, taskId))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"actorEmployeeId\":\"" + ACTOR_ID.value() + "\"}"))
            .andReturn();
    flushAndClear();
    return result;
  }

  /**
   * DB の tasks.backlog_item_id を返す。
   *
   * <p>@Id には AttributeConverter が適用されず、ddl-auto で作られる id 列の型が BIGINT にならないため、テストごとに新しく作る
   * sprint_id（変換後は BIGINT）で行を特定する（UpdateUrgentTaskMediumTest と同じ方針）。
   */
  private @Nullable Object storedBacklogItemId(SnowflakeId sprintId) {
    entityManager.flush();
    List<?> rows =
        entityManager
            .createNativeQuery("select backlog_item_id from undecided_ag.tasks where sprint_id = ?1")
            .setParameter(1, sprintId.value())
            .getResultList();
    assertThat(rows).hasSize(1);
    return rows.get(0);
  }

  private static void assertProblem(MvcResult result, int status) throws Exception {
    assertThat(result.getResponse().getStatus()).isEqualTo(status);
    assertThat(result.getResponse().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
  }

  // ==== 関連は任意 ====

  @Test
  @DisplayName("登録直後のタスクのUser Story IDは、DBでnullのまま保存される")
  void shouldPersistTaskWithoutUserStory() {
    SnowflakeId sprintId = createSprint();
    registerTask(sprintId);

    assertThat(storedBacklogItemId(sprintId)).isNull();
  }

  // ==== 関連の設定 ====

  @Test
  @DisplayName("同じスプリントのUser StoryをPUTで関連付けたとき、200で関連先を返し、DBに保存されTaskUserStoryLinkedが1件発行される")
  void shouldLinkUserStoryAndPersist() throws Exception {
    SnowflakeId sprintId = createSprint();
    SnowflakeId storyId = createUserStoryInSprint(sprintId, null);
    SnowflakeId taskId = registerTask(sprintId);

    MvcResult result = link(sprintId, taskId, storyId);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString())
        .contains("\"taskId\":\"" + taskId.value() + "\"")
        .contains("\"backlogItemId\":\"" + storyId.value() + "\"");
    assertThat(storedBacklogItemId(sprintId)).hasToString(String.valueOf(storyId.value()));
    Task found = taskRepository.findById(taskId).orElseThrow();
    assertThat(found.getBacklogItemId()).isEqualTo(storyId);
    assertThat(found.getVersion()).isEqualTo(1L);
    assertThat(RECORDED_EVENTS).hasSize(1);
    TaskUserStoryLinked linked = (TaskUserStoryLinked) RECORDED_EVENTS.get(0);
    assertThat(linked.taskId()).isEqualTo(taskId);
    assertThat(linked.sprintId()).isEqualTo(sprintId);
    assertThat(linked.backlogItemId()).isEqualTo(storyId);
    assertThat(linked.previousBacklogItemId()).isNull();
    assertThat(linked.linkedBy()).isEqualTo(ACTOR_ID);
  }

  @Test
  @DisplayName("別のUser Storyに関連済みのタスクに関連付けたとき、DBの関連先が置き換わり、イベントの直前の関連先は元のUser Storyになる")
  void shouldReplaceLinkedUserStory() throws Exception {
    SnowflakeId sprintId = createSprint();
    SnowflakeId storyX = createUserStoryInSprint(sprintId, null);
    SnowflakeId storyY = createUserStoryInSprint(sprintId, null);
    SnowflakeId taskId = registerTask(sprintId);
    link(sprintId, taskId, storyX);

    MvcResult result = link(sprintId, taskId, storyY);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(storedBacklogItemId(sprintId)).hasToString(String.valueOf(storyY.value()));
    assertThat(RECORDED_EVENTS).hasSize(2);
    TaskUserStoryLinked replaced = (TaskUserStoryLinked) RECORDED_EVENTS.get(1);
    assertThat(replaced.backlogItemId()).isEqualTo(storyY);
    assertThat(replaced.previousBacklogItemId()).isEqualTo(storyX);
  }

  @Test
  @DisplayName("関連済みと同じUser Storyを関連付けたとき、409のProblem Detailsとなり、関連先は変わらずイベントも追加されない")
  void shouldReturnConflictWhenLinkingSameUserStory() throws Exception {
    SnowflakeId sprintId = createSprint();
    SnowflakeId storyId = createUserStoryInSprint(sprintId, null);
    SnowflakeId taskId = registerTask(sprintId);
    link(sprintId, taskId, storyId);

    assertProblem(link(sprintId, taskId, storyId), 409);

    assertThat(storedBacklogItemId(sprintId)).hasToString(String.valueOf(storyId.value()));
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("User Storyが別のスプリントのSprint Backlog項目にだけあるとき、404のProblem Detailsとなり関連は保存されない")
  void shouldReturnNotFoundWhenUserStoryOnlyInOtherSprint() throws Exception {
    SnowflakeId sprintId = createSprint();
    SnowflakeId otherSprintId = createSprint();
    SnowflakeId storyInOtherSprint = createUserStoryInSprint(otherSprintId, null);
    SnowflakeId taskId = registerTask(sprintId);

    assertProblem(link(sprintId, taskId, storyInOtherSprint), 404);

    assertThat(storedBacklogItemId(sprintId)).isNull();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("User Storyのスプリント内のSprint Backlog項目が論理削除済みのとき、404のProblem Detailsとなり関連は保存されない")
  void shouldReturnNotFoundWhenUserStoryDeletedInSprint() throws Exception {
    SnowflakeId sprintId = createSprint();
    SnowflakeId deletedStory = createUserStoryInSprint(sprintId, BASE.plusDays(1));
    SnowflakeId taskId = registerTask(sprintId);

    assertProblem(link(sprintId, taskId, deletedStory), 404);

    assertThat(storedBacklogItemId(sprintId)).isNull();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("タスクが別のスプリントに所属するとき、404のProblem Detailsとなり関連は保存されない")
  void shouldReturnNotFoundWhenTaskInOtherSprint() throws Exception {
    SnowflakeId sprintId = createSprint();
    SnowflakeId otherSprintId = createSprint();
    SnowflakeId storyInOtherSprint = createUserStoryInSprint(otherSprintId, null);
    SnowflakeId taskId = registerTask(sprintId);

    assertProblem(link(otherSprintId, taskId, storyInOtherSprint), 404);

    assertThat(storedBacklogItemId(sprintId)).isNull();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  // ==== 関連の解除 ====

  @Test
  @DisplayName("関連済みのタスクをDELETEで解除したとき、200でnullの関連先を返し、DBの関連先がnullになりTaskUserStoryUnlinkedが発行される")
  void shouldUnlinkUserStoryAndPersist() throws Exception {
    SnowflakeId sprintId = createSprint();
    SnowflakeId storyId = createUserStoryInSprint(sprintId, null);
    SnowflakeId taskId = registerTask(sprintId);
    link(sprintId, taskId, storyId);

    MvcResult result = unlink(sprintId, taskId);

    assertThat(result.getResponse().getStatus()).isEqualTo(200);
    assertThat(result.getResponse().getContentAsString()).contains("\"backlogItemId\":null");
    assertThat(storedBacklogItemId(sprintId)).isNull();
    Task found = taskRepository.findById(taskId).orElseThrow();
    assertThat(found.getDeletedAt()).isNull();
    assertThat(RECORDED_EVENTS).hasSize(2);
    TaskUserStoryUnlinked unlinked = (TaskUserStoryUnlinked) RECORDED_EVENTS.get(1);
    assertThat(unlinked.taskId()).isEqualTo(taskId);
    assertThat(unlinked.sprintId()).isEqualTo(sprintId);
    assertThat(unlinked.backlogItemId()).isEqualTo(storyId);
    assertThat(unlinked.unlinkedBy()).isEqualTo(ACTOR_ID);
  }

  @Test
  @DisplayName("関連のないタスクを解除しようとしたとき、409のProblem Detailsとなりイベントは発行されない")
  void shouldReturnConflictWhenUnlinkingUnlinkedTask() throws Exception {
    SnowflakeId sprintId = createSprint();
    SnowflakeId taskId = registerTask(sprintId);

    assertProblem(unlink(sprintId, taskId), 409);

    assertThat(storedBacklogItemId(sprintId)).isNull();
    assertThat(RECORDED_EVENTS).isEmpty();
  }

  @Test
  @DisplayName("タスクが存在しないとき、解除は404のProblem Detailsとなる")
  void shouldReturnNotFoundWhenUnlinkingMissingTask() throws Exception {
    SnowflakeId sprintId = createSprint();

    assertProblem(unlink(sprintId, newId()), 404);

    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
