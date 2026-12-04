package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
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
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapPersona;
import undecided.agiloom.requirementBacklog.spi.StoryMapStatus;
import undecided.agiloom.requirementBacklog.spi.StoryMapUpdated;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("StoryMapPersonaCommandServiceの単体テスト（UC-BL-023 Persona設定）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StoryMapPersonaCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(500L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(100L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);
  private static final SnowflakeId MAP_ID = SnowflakeId.of(1000L);
  private static final SnowflakeId UNKNOWN_MAP_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId PERSONA_ID = SnowflakeId.of(7000L);
  private static final SnowflakeId NEW_LINK_ID = SnowflakeId.of(7001L);

  @Mock private StoryMapPersonaRepository storyMapPersonaRepository;
  @Mock private StoryMapSupport support;
  @Mock private StoryMapHistoryRecorder historyRecorder;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private StoryMapPersonaCommandService service;
  private StoryMap map;
  private StoryMapPersona existing;

  @BeforeEach
  void setUp() {
    service =
        new StoryMapPersonaCommandService(
            storyMapPersonaRepository,
            support,
            historyRecorder,
            snowflakeIdGenerator,
            eventPublisher,
            Clock.systemDefaultZone());
    map =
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
    when(support.requireMap(UNKNOWN_MAP_ID))
        .thenThrow(new IllegalArgumentException("Story map not found: " + UNKNOWN_MAP_ID));
    existing =
        StoryMapPersona.builder()
            .id(SnowflakeId.of(7002L))
            .storyMapId(MAP_ID)
            .personaId(PERSONA_ID)
            .createdAt(LocalDateTime.now())
            .build();
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_LINK_ID);
    when(storyMapPersonaRepository.save(any(StoryMapPersona.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private SetStoryMapPersonaCommand setCommand(SnowflakeId mapId, SnowflakeId actor) {
    return SetStoryMapPersonaCommand.builder()
        .storyMapId(mapId)
        .personaId(PERSONA_ID)
        .actorEmployeeId(actor)
        .build();
  }

  private RemoveStoryMapPersonaCommand removeCommand(SnowflakeId mapId, SnowflakeId actor) {
    return RemoveStoryMapPersonaCommand.builder()
        .storyMapId(mapId)
        .personaId(PERSONA_ID)
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("チームメンバーがPersonaを設定したとき、対応表が保存されStoryMapUpdatedが発行されること")
  void shouldSetPersona() {
    when(storyMapPersonaRepository.findByStoryMapIdAndPersonaId(MAP_ID, PERSONA_ID))
        .thenReturn(Optional.empty());

    service.execute(setCommand(MAP_ID, MEMBER_ID));

    ArgumentCaptor<StoryMapPersona> captor = ArgumentCaptor.forClass(StoryMapPersona.class);
    verify(storyMapPersonaRepository).save(captor.capture());
    assertThat(captor.getValue().getId()).isEqualTo(NEW_LINK_ID);
    assertThat(captor.getValue().getStoryMapId()).isEqualTo(MAP_ID);
    assertThat(captor.getValue().getPersonaId()).isEqualTo(PERSONA_ID);
    verify(support).touchMap(any(), any(), any());
    verify(eventPublisher).publishEvent(any(StoryMapUpdated.class));
  }

  @Test
  @DisplayName("存在しないマップに設定したとき、IllegalArgumentExceptionとなり保存されないこと")
  void shouldFailSetWhenMapNotFound() {
    assertThatThrownBy(() -> service.execute(setCommand(UNKNOWN_MAP_ID, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(storyMapPersonaRepository, never()).save(any());
  }

  @Test
  @DisplayName("チームメンバーでない人が設定したとき、権限エラーとなり保存されないこと")
  void shouldFailSetWhenNotEditor() {
    doThrow(new BacklogItemPermissionDeniedException("Only team members can edit a story map"))
        .when(support)
        .requireEditor(map, OUTSIDER_ID);

    assertThatThrownBy(() -> service.execute(setCommand(MAP_ID, OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
    verify(storyMapPersonaRepository, never()).save(any());
  }

  @Test
  @DisplayName("設定済みのPersonaを再設定したとき、IllegalStateExceptionとなり保存されないこと")
  void shouldFailSetWhenAlreadySet() {
    when(storyMapPersonaRepository.findByStoryMapIdAndPersonaId(MAP_ID, PERSONA_ID))
        .thenReturn(Optional.of(existing));

    assertThatThrownBy(() -> service.execute(setCommand(MAP_ID, MEMBER_ID)))
        .isInstanceOf(IllegalStateException.class);
    verify(storyMapPersonaRepository, never()).save(any());
  }

  @Test
  @DisplayName("設定済みのPersonaを解除したとき、対応表が削除されStoryMapUpdatedが発行されること")
  void shouldRemovePersona() {
    when(storyMapPersonaRepository.findByStoryMapIdAndPersonaId(MAP_ID, PERSONA_ID))
        .thenReturn(Optional.of(existing));

    service.execute(removeCommand(MAP_ID, MEMBER_ID));

    verify(storyMapPersonaRepository).delete(existing);
    verify(eventPublisher).publishEvent(any(StoryMapUpdated.class));
  }

  @Test
  @DisplayName("未設定のPersonaを解除したとき、IllegalArgumentExceptionとなり削除されないこと")
  void shouldFailRemoveWhenNotSet() {
    when(storyMapPersonaRepository.findByStoryMapIdAndPersonaId(MAP_ID, PERSONA_ID))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(removeCommand(MAP_ID, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(storyMapPersonaRepository, never()).delete(any());
  }

  @Test
  @DisplayName("チームメンバーでない人が解除したとき、権限エラーとなり削除されないこと")
  void shouldFailRemoveWhenNotEditor() {
    doThrow(new BacklogItemPermissionDeniedException("Only team members can edit a story map"))
        .when(support)
        .requireEditor(map, OUTSIDER_ID);

    assertThatThrownBy(() -> service.execute(removeCommand(MAP_ID, OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
    verify(storyMapPersonaRepository, never()).delete(any());
  }
}
