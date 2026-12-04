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
import org.junit.jupiter.api.Nested;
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
import undecided.agiloom.requirementBacklog.spi.StoryMapUpdated;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("StoryMapCommandServiceの単体テスト（UC-BL-023 第1段）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StoryMapCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId UNKNOWN_TEAM_ID = SnowflakeId.of(20L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(500L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(100L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);
  private static final SnowflakeId MAP_ID = SnowflakeId.of(1000L);
  private static final SnowflakeId ACTIVITY_ID = SnowflakeId.of(2000L);
  private static final SnowflakeId TASK_ID = SnowflakeId.of(3000L);

  @Mock private StoryMapRepository storyMapRepository;
  @Mock private StoryMapActivityRepository storyMapActivityRepository;
  @Mock private StoryMapTaskRepository storyMapTaskRepository;
  @Mock private StoryMapStoryRepository storyMapStoryRepository;
  @Mock private StoryMapPersonaRepository storyMapPersonaRepository;
  @Mock private StoryMapReleaseSliceRepository releaseSliceRepository;
  @Mock private ReleaseSliceStoryRepository releaseSliceStoryRepository;
  @Mock private StoryMapSupport support;
  @Mock private StoryMapHistoryRecorder historyRecorder;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private StoryMapCommandService service;
  private StoryMap existingMap;

  @BeforeEach
  void setUp() {
    service =
        new StoryMapCommandService(
            storyMapRepository,
            storyMapActivityRepository,
            storyMapTaskRepository,
            storyMapStoryRepository,
            storyMapPersonaRepository,
            releaseSliceRepository,
            releaseSliceStoryRepository,
            support,
            historyRecorder,
            snowflakeIdGenerator,
            eventPublisher,
            Clock.systemDefaultZone());
    ScrumTeamSubset team =
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Test Team")
            .poEmployeeId(PO_ID)
            .memberEmployeeIds(List.of(PO_ID, MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build();
    when(support.requireTeam(TEAM_ID)).thenReturn(team);
    when(support.requireTeam(UNKNOWN_TEAM_ID))
        .thenThrow(new IllegalArgumentException("Scrum team not found: " + UNKNOWN_TEAM_ID));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(MAP_ID);
    when(storyMapRepository.save(any(StoryMap.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    existingMap =
        StoryMap.builder()
            .id(MAP_ID)
            .scrumTeamId(TEAM_ID)
            .productId(PRODUCT_ID)
            .mapName("既存マップ")
            .creatorEmployeeId(PO_ID)
            .status(StoryMapStatus.DRAFT)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(support.requireMap(MAP_ID)).thenReturn(existingMap);
  }

  private CreateStoryMapCommand createCommand(String mapName, SnowflakeId actor) {
    return CreateStoryMapCommand.builder()
        .scrumTeamId(TEAM_ID)
        .productId(PRODUCT_ID)
        .mapName(mapName)
        .description("マップの説明")
        .actorEmployeeId(actor)
        .build();
  }

  @Nested
  @DisplayName("作成")
  class CreateTest {

    @Test
    @DisplayName("チームメンバーがマップを作成したとき、状態DRAFTで登録されEVT-BL-022が発行されること")
    void shouldCreateMapAndPublishEvent() {
      SnowflakeId id = service.execute(createCommand("購入体験マップ", MEMBER_ID));

      assertThat(id).isEqualTo(MAP_ID);
      ArgumentCaptor<StoryMap> captor = ArgumentCaptor.forClass(StoryMap.class);
      verify(storyMapRepository).save(captor.capture());
      StoryMap saved = captor.getValue();
      assertThat(saved.getScrumTeamId()).isEqualTo(TEAM_ID);
      assertThat(saved.getProductId()).isEqualTo(PRODUCT_ID);
      assertThat(saved.getMapName()).isEqualTo("購入体験マップ");
      assertThat(saved.getStatus()).isEqualTo(StoryMapStatus.DRAFT);
      assertThat(saved.getCreatorEmployeeId()).isEqualTo(MEMBER_ID);

      ArgumentCaptor<StoryMapUpdated> eventCaptor = ArgumentCaptor.forClass(StoryMapUpdated.class);
      verify(eventPublisher).publishEvent(eventCaptor.capture());
      assertThat(eventCaptor.getValue().storyMapId()).isEqualTo(MAP_ID);
      assertThat(eventCaptor.getValue().scrumTeamId()).isEqualTo(TEAM_ID);
      assertThat(eventCaptor.getValue().actorEmployeeId()).isEqualTo(MEMBER_ID);
    }

    @Test
    @DisplayName("マップ名が空白のとき、エラーとなり保存されないこと")
    void shouldFailWhenMapNameBlank() {
      assertThatThrownBy(() -> service.execute(createCommand(" ", MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class);
      verify(storyMapRepository, never()).save(any());
    }

    @Test
    @DisplayName("マップ名が200文字を超えるとき、エラーとなり保存されないこと")
    void shouldFailWhenMapNameTooLong() {
      String tooLong = "あ".repeat(StoryMap.MAP_NAME_MAX_LENGTH + 1);
      assertThatThrownBy(() -> service.execute(createCommand(tooLong, MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class);
      verify(storyMapRepository, never()).save(any());
    }

    @Test
    @DisplayName("チームメンバーでない者がマップを作成したとき、権限エラーとなり保存されないこと")
    void shouldDenyNonMember() {
      assertThatThrownBy(() -> service.execute(createCommand("マップ", OUTSIDER_ID)))
          .isInstanceOf(BacklogItemPermissionDeniedException.class);
      verify(storyMapRepository, never()).save(any());
    }

    @Test
    @DisplayName("存在しないチームへマップを作成したとき、エラーとなり保存されないこと")
    void shouldFailWhenTeamNotFound() {
      CreateStoryMapCommand command =
          CreateStoryMapCommand.builder()
              .scrumTeamId(UNKNOWN_TEAM_ID)
              .productId(PRODUCT_ID)
              .mapName("マップ")
              .actorEmployeeId(MEMBER_ID)
              .build();
      assertThatThrownBy(() -> service.execute(command))
          .isInstanceOf(IllegalArgumentException.class);
      verify(storyMapRepository, never()).save(any());
    }
  }

  @Nested
  @DisplayName("更新と削除")
  class UpdateDeleteTest {

    @Test
    @DisplayName("メンバーがマップを更新したとき、名称・説明・状態が更新され更新者が記録されること")
    void shouldUpdateMap() {
      service.execute(
          UpdateStoryMapCommand.builder()
              .storyMapId(MAP_ID)
              .mapName("新しいマップ名")
              .description("新しい説明")
              .status(StoryMapStatus.IN_PROGRESS)
              .actorEmployeeId(MEMBER_ID)
              .build());

      assertThat(existingMap.getMapName()).isEqualTo("新しいマップ名");
      assertThat(existingMap.getDescription()).isEqualTo("新しい説明");
      assertThat(existingMap.getStatus()).isEqualTo(StoryMapStatus.IN_PROGRESS);
      assertThat(existingMap.getUpdatedByEmployeeId()).isEqualTo(MEMBER_ID);
      verify(storyMapRepository).save(existingMap);
      verify(eventPublisher).publishEvent(any(StoryMapUpdated.class));
    }

    @Test
    @DisplayName("メンバーがマップを削除したとき、配下のActivity・Task・配置も削除されること")
    void shouldDeleteMapWithChildren() {
      StoryMapActivity activity =
          StoryMapActivity.builder()
              .id(ACTIVITY_ID)
              .storyMapId(MAP_ID)
              .name("活動")
              .displayOrder(0)
              .createdAt(LocalDateTime.now())
              .updatedAt(LocalDateTime.now())
              .build();
      StoryMapTask task =
          StoryMapTask.builder()
              .id(TASK_ID)
              .activityId(ACTIVITY_ID)
              .name("行動")
              .displayOrder(0)
              .createdAt(LocalDateTime.now())
              .updatedAt(LocalDateTime.now())
              .build();
      when(storyMapActivityRepository.findByStoryMapIdOrderByDisplayOrderAsc(MAP_ID))
          .thenReturn(List.of(activity));
      when(storyMapTaskRepository.findByActivityIdIn(List.of(ACTIVITY_ID)))
          .thenReturn(List.of(task));
      when(storyMapRepository.findById(MAP_ID)).thenReturn(Optional.of(existingMap));

      service.execute(
          DeleteStoryMapCommand.builder().storyMapId(MAP_ID).actorEmployeeId(PO_ID).build());

      verify(storyMapStoryRepository).deleteByTaskIdIn(List.of(TASK_ID));
      verify(storyMapTaskRepository).deleteByActivityIdIn(List.of(ACTIVITY_ID));
      verify(storyMapActivityRepository).deleteByStoryMapId(MAP_ID);
      verify(storyMapRepository).delete(existingMap);
    }
  }
}
