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
import undecided.agiloom.requirementBacklog.spi.StoryMapReleaseSlice;
import undecided.agiloom.requirementBacklog.spi.StoryMapStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("StoryMapReleaseSliceCommandServiceの単体テスト（UC-BL-023 第2段）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StoryMapReleaseSliceCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(500L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(100L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId MAP_ID = SnowflakeId.of(1000L);
  private static final SnowflakeId SLICE_ID_1 = SnowflakeId.of(6000L);
  private static final SnowflakeId SLICE_ID_2 = SnowflakeId.of(6001L);
  private static final SnowflakeId NEW_SLICE_ID = SnowflakeId.of(6002L);

  @Mock private StoryMapReleaseSliceRepository releaseSliceRepository;
  @Mock private ReleaseSliceStoryRepository releaseSliceStoryRepository;
  @Mock private StoryMapSupport support;
  @Mock private StoryMapHistoryRecorder historyRecorder;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private StoryMapReleaseSliceCommandService service;
  private StoryMapReleaseSlice slice1;
  private StoryMapReleaseSlice slice2;

  private StoryMapReleaseSlice slice(SnowflakeId id, String name, int order) {
    return StoryMapReleaseSlice.builder()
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
        new StoryMapReleaseSliceCommandService(
            releaseSliceRepository,
            releaseSliceStoryRepository,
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
    slice1 = slice(SLICE_ID_1, "MVP", 0);
    slice2 = slice(SLICE_ID_2, "第2リリース", 1);
    when(releaseSliceRepository.findByStoryMapIdOrderByDisplayOrderAsc(MAP_ID))
        .thenReturn(List.of(slice1, slice2));
    when(releaseSliceRepository.findById(SLICE_ID_1)).thenReturn(Optional.of(slice1));
    when(releaseSliceRepository.findById(SLICE_ID_2)).thenReturn(Optional.of(slice2));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_SLICE_ID);
    when(releaseSliceRepository.save(any(StoryMapReleaseSlice.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Test
  @DisplayName("メンバーがRelease Sliceを追加したとき、表示順序が末尾で登録されること")
  void shouldAddSliceAtEnd() {
    SnowflakeId id =
        service.execute(
            AddStoryMapReleaseSliceCommand.builder()
                .storyMapId(MAP_ID)
                .name("第3リリース")
                .description("提供価値")
                .actorEmployeeId(MEMBER_ID)
                .build());

    assertThat(id).isEqualTo(NEW_SLICE_ID);
    ArgumentCaptor<StoryMapReleaseSlice> captor = ArgumentCaptor.forClass(StoryMapReleaseSlice.class);
    verify(releaseSliceRepository).save(captor.capture());
    assertThat(captor.getValue().getName()).isEqualTo("第3リリース");
    assertThat(captor.getValue().getDisplayOrder()).isEqualTo(2);
  }

  @Test
  @DisplayName("Slice名が200文字を超えるとき、エラーとなり保存されないこと")
  void shouldFailWhenNameTooLong() {
    String tooLong = "あ".repeat(StoryMapReleaseSlice.NAME_MAX_LENGTH + 1);
    assertThatThrownBy(
            () ->
                service.execute(
                    AddStoryMapReleaseSliceCommand.builder()
                        .storyMapId(MAP_ID)
                        .name(tooLong)
                        .actorEmployeeId(MEMBER_ID)
                        .build()))
        .isInstanceOf(IllegalArgumentException.class);
    verify(releaseSliceRepository, never()).save(any());
  }

  @Test
  @DisplayName("Sliceを更新したとき、名称と説明が変わること")
  void shouldUpdateSlice() {
    service.execute(
        UpdateStoryMapReleaseSliceCommand.builder()
            .sliceId(SLICE_ID_1)
            .name("MVP改")
            .description("説明改")
            .actorEmployeeId(MEMBER_ID)
            .build());

    assertThat(slice1.getName()).isEqualTo("MVP改");
    assertThat(slice1.getDescription()).isEqualTo("説明改");
    verify(releaseSliceRepository).save(slice1);
  }

  @Test
  @DisplayName("Sliceを削除したとき、配下の割り当ても削除されること")
  void shouldDeleteSliceWithAssignments() {
    service.execute(
        DeleteStoryMapReleaseSliceCommand.builder()
            .sliceId(SLICE_ID_1)
            .actorEmployeeId(PO_ID)
            .build());

    verify(releaseSliceStoryRepository).deleteByReleaseSliceId(SLICE_ID_1);
    verify(releaseSliceRepository).delete(slice1);
  }

  @Test
  @DisplayName("Sliceを並べ替えたとき、指定順に表示順序が振り直されること")
  void shouldReorderSlices() {
    service.execute(
        ReorderStoryMapReleaseSlicesCommand.builder()
            .storyMapId(MAP_ID)
            .sliceIds(List.of(SLICE_ID_2, SLICE_ID_1))
            .actorEmployeeId(MEMBER_ID)
            .build());

    assertThat(slice2.getDisplayOrder()).isEqualTo(0);
    assertThat(slice1.getDisplayOrder()).isEqualTo(1);
  }

  @Test
  @DisplayName("並べ替えのID集合が既存と一致しないとき、エラーとなること")
  void shouldFailWhenReorderIdsMismatch() {
    assertThatThrownBy(
            () ->
                service.execute(
                    ReorderStoryMapReleaseSlicesCommand.builder()
                        .storyMapId(MAP_ID)
                        .sliceIds(List.of(SLICE_ID_1))
                        .actorEmployeeId(MEMBER_ID)
                        .build()))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
