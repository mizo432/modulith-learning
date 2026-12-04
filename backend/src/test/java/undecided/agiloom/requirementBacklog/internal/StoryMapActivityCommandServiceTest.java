package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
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
@DisplayName("StoryMapActivityCommandServiceの単体テスト（UC-BL-023 第1段）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StoryMapActivityCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(500L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(100L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId MAP_ID = SnowflakeId.of(1000L);
  private static final SnowflakeId ACTIVITY_ID_1 = SnowflakeId.of(2000L);
  private static final SnowflakeId ACTIVITY_ID_2 = SnowflakeId.of(2001L);
  private static final SnowflakeId NEW_ACTIVITY_ID = SnowflakeId.of(2002L);
  private static final SnowflakeId TASK_ID = SnowflakeId.of(3000L);

  @Mock private StoryMapActivityRepository storyMapActivityRepository;
  @Mock private StoryMapTaskRepository storyMapTaskRepository;
  @Mock private StoryMapStoryRepository storyMapStoryRepository;
  @Mock private StoryMapSupport support;
  @Mock private StoryMapHistoryRecorder historyRecorder;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private StoryMapActivityCommandService service;
  private StoryMapActivity activity1;
  private StoryMapActivity activity2;

  private StoryMapActivity activity(SnowflakeId id, String name, int order) {
    return StoryMapActivity.builder()
        .id(id)
        .storyMapId(MAP_ID)
        .name(name)
        .displayOrder(order)
        .createdAt(LocalDateTime.now())
        .updatedAt(LocalDateTime.now())
        .build();
  }

  @BeforeEach
  void setUp() {
    service =
        new StoryMapActivityCommandService(
            storyMapActivityRepository,
            storyMapTaskRepository,
            storyMapStoryRepository,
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
    activity1 = activity(ACTIVITY_ID_1, "探す", 0);
    activity2 = activity(ACTIVITY_ID_2, "買う", 1);
    when(storyMapActivityRepository.findByStoryMapIdOrderByDisplayOrderAsc(MAP_ID))
        .thenReturn(List.of(activity1, activity2));
    when(storyMapActivityRepository.findById(ACTIVITY_ID_1)).thenReturn(Optional.of(activity1));
    when(storyMapActivityRepository.findById(ACTIVITY_ID_2)).thenReturn(Optional.of(activity2));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_ACTIVITY_ID);
    when(storyMapActivityRepository.save(any(StoryMapActivity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Test
  @DisplayName("メンバーがActivityを追加したとき、表示順序が末尾で登録されること")
  void shouldAddActivityAtEnd() {
    SnowflakeId id =
        service.execute(
            AddStoryMapActivityCommand.builder()
                .storyMapId(MAP_ID)
                .name("受け取る")
                .actorEmployeeId(MEMBER_ID)
                .build());

    assertThat(id).isEqualTo(NEW_ACTIVITY_ID);
    ArgumentCaptor<StoryMapActivity> captor = ArgumentCaptor.forClass(StoryMapActivity.class);
    verify(storyMapActivityRepository).save(captor.capture());
    assertThat(captor.getValue().getName()).isEqualTo("受け取る");
    assertThat(captor.getValue().getDisplayOrder()).isEqualTo(2);
  }

  @Test
  @DisplayName("Activity名が255文字を超えるとき、エラーとなり保存されないこと")
  void shouldFailWhenNameTooLong() {
    String tooLong = "あ".repeat(StoryMapActivity.NAME_MAX_LENGTH + 1);
    assertThatThrownBy(
            () ->
                service.execute(
                    AddStoryMapActivityCommand.builder()
                        .storyMapId(MAP_ID)
                        .name(tooLong)
                        .actorEmployeeId(MEMBER_ID)
                        .build()))
        .isInstanceOf(IllegalArgumentException.class);
    verify(storyMapActivityRepository, never()).save(any());
  }

  @Test
  @DisplayName("Activityを並べ替えたとき、指定順に表示順序が振り直されること")
  void shouldReorderActivities() {
    service.execute(
        ReorderStoryMapActivitiesCommand.builder()
            .storyMapId(MAP_ID)
            .activityIds(List.of(ACTIVITY_ID_2, ACTIVITY_ID_1))
            .actorEmployeeId(MEMBER_ID)
            .build());

    assertThat(activity2.getDisplayOrder()).isEqualTo(0);
    assertThat(activity1.getDisplayOrder()).isEqualTo(1);
  }

  @Test
  @DisplayName("並べ替えのID集合が既存と一致しないとき、エラーとなること")
  void shouldFailWhenReorderIdsMismatch() {
    assertThatThrownBy(
            () ->
                service.execute(
                    ReorderStoryMapActivitiesCommand.builder()
                        .storyMapId(MAP_ID)
                        .activityIds(List.of(ACTIVITY_ID_1))
                        .actorEmployeeId(MEMBER_ID)
                        .build()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("メンバーがActivityを削除したとき、配下のTaskと配置も削除されること")
  void shouldDeleteActivityWithChildren() {
    StoryMapTask task =
        StoryMapTask.builder()
            .id(TASK_ID)
            .activityId(ACTIVITY_ID_1)
            .name("行動")
            .displayOrder(0)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(storyMapTaskRepository.findByActivityIdIn(List.of(ACTIVITY_ID_1)))
        .thenReturn(List.of(task));

    service.execute(
        DeleteStoryMapActivityCommand.builder()
            .activityId(ACTIVITY_ID_1)
            .actorEmployeeId(PO_ID)
            .build());

    verify(storyMapStoryRepository).deleteByTaskIdIn(List.of(TASK_ID));
    verify(storyMapTaskRepository).deleteByActivityId(ACTIVITY_ID_1);
    verify(storyMapActivityRepository).delete(activity1);
  }
}
