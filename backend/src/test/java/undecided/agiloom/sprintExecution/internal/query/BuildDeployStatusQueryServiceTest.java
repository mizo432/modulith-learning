package undecided.agiloom.sprintExecution.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.PipelineStatus;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("BuildDeployStatusQueryServiceのテスト（UC-SP-019 ビルド・デプロイ状況を確認する、#1076）")
class BuildDeployStatusQueryServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(6001L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 10, 0);

  @Mock private SprintRepository sprintRepository;
  @Mock private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Mock private CiCdPipelineClient ciCdPipelineClient;

  private BuildDeployStatusQueryService service;

  @BeforeEach
  void setUp() {
    service =
        new BuildDeployStatusQueryService(
            sprintRepository, sprintBacklogItemRepository, ciCdPipelineClient);
  }

  private static Sprint sprint(@Nullable LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(SnowflakeId.of(3001L))
        .sprintNumber(1)
        .title("Sprint 1")
        .status(SprintStatus.ACTIVE)
        .teamId(SnowflakeId.of(2000L))
        .createdAt(NOW)
        .updatedAt(NOW)
        .deletedAt(deletedAt)
        .build();
  }

  private static SprintBacklogItem item(SnowflakeId sprintId, @Nullable LocalDateTime deletedAt) {
    return SprintBacklogItem.create(
        ITEM_ID,
        sprintId,
        SnowflakeId.of(4001L),
        "ログイン画面を実装する",
        TaskStatus.IN_PROGRESS,
        SnowflakeId.of(8001L),
        NOW,
        NOW,
        deletedAt);
  }

  @Test
  @DisplayName("スプリント内の未削除の項目を指定したとき、ES-04 から取得したビルド・デプロイ状況を返す")
  void shouldReturnStatusFromCiCdPipeline() {
    BuildDeployStatus fromCiCd =
        new BuildDeployStatus(
            PipelineStatus.SUCCESS,
            "https://ci.example.com/builds/42",
            PipelineStatus.FAILURE,
            "https://ci.example.com/deploys/7");
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(SPRINT_ID, null)));
    when(ciCdPipelineClient.fetch(ITEM_ID)).thenReturn(fromCiCd);

    BuildDeployStatus result = service.getBuildDeployStatus(SPRINT_ID, ITEM_ID);

    assertThat(result).isEqualTo(fromCiCd);
  }

  @Test
  @DisplayName("スプリントが存在しないとき、404相当の例外を投げ、ES-04 を呼ばない")
  void shouldRejectMissingSprint() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getBuildDeployStatus(SPRINT_ID, ITEM_ID))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(ciCdPipelineClient);
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、404相当の例外を投げ、ES-04 を呼ばない")
  void shouldRejectDeletedSprint() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(NOW)));

    assertThatThrownBy(() -> service.getBuildDeployStatus(SPRINT_ID, ITEM_ID))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(ciCdPipelineClient);
  }

  @Test
  @DisplayName("Sprint Backlog 項目が存在しないとき、404相当の例外を投げ、ES-04 を呼ばない")
  void shouldRejectMissingItem() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getBuildDeployStatus(SPRINT_ID, ITEM_ID))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(ciCdPipelineClient);
  }

  @Test
  @DisplayName("Sprint Backlog 項目が論理削除済みのとき、404相当の例外を投げ、ES-04 を呼ばない")
  void shouldRejectDeletedItem() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(SPRINT_ID, NOW)));

    assertThatThrownBy(() -> service.getBuildDeployStatus(SPRINT_ID, ITEM_ID))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(ciCdPipelineClient);
  }

  @Test
  @DisplayName("Sprint Backlog 項目が別スプリントに属するとき、404相当の例外を投げ、ES-04 を呼ばない")
  void shouldRejectItemOfAnotherSprint() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(OTHER_SPRINT_ID, null)));

    assertThatThrownBy(() -> service.getBuildDeployStatus(SPRINT_ID, ITEM_ID))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(ciCdPipelineClient);
  }

  @Test
  @DisplayName("ES-04 との連携に失敗したとき、CI/CD 連携例外を握りつぶさずに伝える（代替フロー4a）")
  void shouldPropagateCiCdFailure() {
    CiCdPipelineException failure =
        new CiCdPipelineException("ES-04 connection failed", new IOException());
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(ITEM_ID))
        .thenReturn(Optional.of(item(SPRINT_ID, null)));
    when(ciCdPipelineClient.fetch(ITEM_ID)).thenThrow(failure);

    assertThatThrownBy(() -> service.getBuildDeployStatus(SPRINT_ID, ITEM_ID)).isSameAs(failure);
  }
}
