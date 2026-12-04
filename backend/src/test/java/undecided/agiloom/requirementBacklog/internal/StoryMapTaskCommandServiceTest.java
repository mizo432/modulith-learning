package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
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
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapActivity;
import undecided.agiloom.requirementBacklog.spi.StoryMapStatus;
import undecided.agiloom.requirementBacklog.spi.StoryMapTask;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("StoryMapTaskCommandServiceの単体テスト（UC-BL-023 第1段）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StoryMapTaskCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(500L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(100L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId MAP_ID = SnowflakeId.of(1000L);
  private static final SnowflakeId ACTIVITY_ID_1 = SnowflakeId.of(2000L);
  private static final SnowflakeId ACTIVITY_ID_2 = SnowflakeId.of(2001L);
  private static final SnowflakeId TASK_ID_1 = SnowflakeId.of(3000L);
  private static final SnowflakeId NEW_TASK_ID = SnowflakeId.of(3001L);

  @Mock private StoryMapTaskRepository storyMapTaskRepository;
  @Mock private StoryMapStoryRepository storyMapStoryRepository;
  @Mock private StoryMapActivityRepository storyMapActivityRepository;
  @Mock private StoryMapSupport support;
  @Mock private StoryMapHistoryRecorder historyRecorder;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private StoryMapTaskCommandService service;
  private StoryMapTask task1;

  private StoryMapActivity activity(SnowflakeId id) {
    return StoryMapActivity.builder()
        .id(id)
        .storyMapId(MAP_ID)
        .name("活動")
        .displayOrder(0)
        .createdAt(LocalDateTime.now())
        .updatedAt(LocalDateTime.now())
        .build();
  }

  @BeforeEach
  void setUp() {
    service =
        new StoryMapTaskCommandService(
            storyMapTaskRepository,
            storyMapStoryRepository,
            storyMapActivityRepository,
            support,
            historyRecorder,
            snowflakeIdGenerator,
            eventPublisher,
            Clock.systemDefaultZone());
    StoryMap map =
        StoryMap.builder()
            .id(MAP_ID)
            .scrumTeamId(TEAM_ID)
            .productId(PRODUCT_ID)
            .mapName("マップ")
            .creatorEmployeeId(PO_ID)
            .status(StoryMapStatus.DRAFT)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(support.requireMap(MAP_ID)).thenReturn(map);
    when(storyMapActivityRepository.findById(ACTIVITY_ID_1))
        .thenReturn(Optional.of(activity(ACTIVITY_ID_1)));
    when(storyMapActivityRepository.findById(ACTIVITY_ID_2))
        .thenReturn(Optional.of(activity(ACTIVITY_ID_2)));
    task1 =
        StoryMapTask.builder()
            .id(TASK_ID_1)
            .activityId(ACTIVITY_ID_1)
            .name("商品を探す")
            .displayOrder(0)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(storyMapTaskRepository.findById(TASK_ID_1)).thenReturn(Optional.of(task1));
    when(storyMapTaskRepository.findByActivityIdOrderByDisplayOrderAsc(ACTIVITY_ID_1))
        .thenReturn(List.of(task1));
    when(storyMapTaskRepository.findByActivityIdOrderByDisplayOrderAsc(ACTIVITY_ID_2))
        .thenReturn(List.of());
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_TASK_ID);
    when(storyMapTaskRepository.save(any(StoryMapTask.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Test
  @DisplayName("メンバーがTaskを追加したとき、表示順序が末尾で登録されること")
  void shouldAddTaskAtEnd() {
    SnowflakeId id =
        service.execute(
            AddStoryMapTaskCommand.builder()
                .activityId(ACTIVITY_ID_1)
                .name("条件で絞り込む")
                .actorEmployeeId(MEMBER_ID)
                .build());

    assertThat(id).isEqualTo(NEW_TASK_ID);
    ArgumentCaptor<StoryMapTask> captor = ArgumentCaptor.forClass(StoryMapTask.class);
    verify(storyMapTaskRepository).save(captor.capture());
    assertThat(captor.getValue().getName()).isEqualTo("条件で絞り込む");
    assertThat(captor.getValue().getDisplayOrder()).isEqualTo(1);
  }

  @Test
  @DisplayName("Taskを別のActivityへ移動したとき、所属が変わり移動先の末尾になること")
  void shouldMoveTaskToAnotherActivity() {
    service.execute(
        UpdateStoryMapTaskCommand.builder()
            .taskId(TASK_ID_1)
            .name("商品を探す")
            .targetActivityId(ACTIVITY_ID_2)
            .actorEmployeeId(MEMBER_ID)
            .build());

    assertThat(task1.getActivityId()).isEqualTo(ACTIVITY_ID_2);
    assertThat(task1.getDisplayOrder()).isEqualTo(0);
    verify(storyMapTaskRepository).save(task1);
  }

  @Test
  @DisplayName("メンバーがTaskを削除したとき、配下の配置も削除されること")
  void shouldDeleteTaskWithStories() {
    service.execute(
        DeleteStoryMapTaskCommand.builder().taskId(TASK_ID_1).actorEmployeeId(PO_ID).build());

    verify(storyMapStoryRepository).deleteByTaskId(TASK_ID_1);
    verify(storyMapTaskRepository).delete(task1);
  }
}
