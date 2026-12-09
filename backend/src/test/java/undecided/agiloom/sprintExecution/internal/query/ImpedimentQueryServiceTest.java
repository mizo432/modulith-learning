package undecided.agiloom.sprintExecution.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.sprintExecution.internal.ImpedimentRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ImpedimentQueryServiceのテスト（UC-SP-011 障害を参照する）")
class ImpedimentQueryServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId IMPEDIMENT_ID = SnowflakeId.of(5001L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 9, 10, 0);

  @Mock private SprintRepository sprintRepository;
  @Mock private ImpedimentRepository impedimentRepository;

  private ImpedimentQueryService service;

  @BeforeEach
  void setUp() {
    service = new ImpedimentQueryService(sprintRepository, impedimentRepository);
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

  private static Impediment impediment(
      SnowflakeId id, SnowflakeId sprintId, @Nullable LocalDateTime deletedAt) {
    return Impediment.create(
        id,
        sprintId,
        "テスト環境がダウンしている",
        "テストサーバーが起動しない",
        null,
        null,
        ImpedimentStatus.NEW,
        null,
        NOW,
        NOW,
        deletedAt);
  }

  @Test
  @DisplayName("スプリントの障害一覧を取得したとき、論理削除を除いた登録順の一覧を返す")
  void shouldFindAllBySprintId() {
    Impediment first = impediment(IMPEDIMENT_ID, SPRINT_ID, null);
    Impediment second = impediment(SnowflakeId.of(5002L), SPRINT_ID, null);
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(impedimentRepository.findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(SPRINT_ID))
        .thenReturn(List.of(first, second));

    List<Impediment> result = service.findAllBySprintId(SPRINT_ID);

    assertThat(result).containsExactly(first, second);
  }

  @Test
  @DisplayName("スプリントに障害が無いとき、空の一覧を返す")
  void shouldReturnEmptyListWhenNoImpediments() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(impedimentRepository.findBySprintIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(SPRINT_ID))
        .thenReturn(List.of());

    assertThat(service.findAllBySprintId(SPRINT_ID)).isEmpty();
  }

  @Test
  @DisplayName("スプリントが存在しないとき、一覧取得はEntityNotFoundExceptionを投げる")
  void shouldThrowWhenSprintNotFoundOnList() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.findAllBySprintId(SPRINT_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found: 1001");
    verifyNoInteractions(impedimentRepository);
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、一覧取得はEntityNotFoundExceptionを投げる")
  void shouldThrowWhenSprintDeletedOnList() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(NOW)));

    assertThatThrownBy(() -> service.findAllBySprintId(SPRINT_ID))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(impedimentRepository);
  }

  @Test
  @DisplayName("スプリント内の障害を指定したとき、その障害を返す")
  void shouldGetBySprintIdAndId() {
    Impediment found = impediment(IMPEDIMENT_ID, SPRINT_ID, null);
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(impedimentRepository.findById(IMPEDIMENT_ID)).thenReturn(Optional.of(found));

    assertThat(service.getBySprintIdAndId(SPRINT_ID, IMPEDIMENT_ID)).isSameAs(found);
  }

  @Test
  @DisplayName("スプリントが存在しないとき、詳細取得はEntityNotFoundExceptionを投げる")
  void shouldThrowWhenSprintNotFoundOnDetail() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getBySprintIdAndId(SPRINT_ID, IMPEDIMENT_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found: 1001");
    verifyNoInteractions(impedimentRepository);
  }

  @Test
  @DisplayName("障害が存在しないとき、詳細取得はEntityNotFoundExceptionを投げる")
  void shouldThrowWhenImpedimentNotFound() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(impedimentRepository.findById(IMPEDIMENT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getBySprintIdAndId(SPRINT_ID, IMPEDIMENT_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Impediment not found: 5001");
  }

  @Test
  @DisplayName("障害が論理削除済みのとき、詳細取得はEntityNotFoundExceptionを投げる")
  void shouldThrowWhenImpedimentDeleted() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(impedimentRepository.findById(IMPEDIMENT_ID))
        .thenReturn(Optional.of(impediment(IMPEDIMENT_ID, SPRINT_ID, NOW)));

    assertThatThrownBy(() -> service.getBySprintIdAndId(SPRINT_ID, IMPEDIMENT_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Impediment not found: 5001");
  }

  @Test
  @DisplayName("障害が別スプリントのものであるとき、詳細取得はEntityNotFoundExceptionを投げる")
  void shouldThrowWhenImpedimentBelongsToOtherSprint() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(impedimentRepository.findById(IMPEDIMENT_ID))
        .thenReturn(Optional.of(impediment(IMPEDIMENT_ID, OTHER_SPRINT_ID, null)));

    assertThatThrownBy(() -> service.getBySprintIdAndId(SPRINT_ID, IMPEDIMENT_ID))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Impediment not found: 5001");
  }

  @Test
  @DisplayName("IDで障害を検索したとき、リポジトリの結果をそのまま返す")
  void shouldFindById() {
    Impediment found = impediment(IMPEDIMENT_ID, SPRINT_ID, null);
    when(impedimentRepository.findById(IMPEDIMENT_ID)).thenReturn(Optional.of(found));

    assertThat(service.findById(IMPEDIMENT_ID)).containsSame(found);
  }
}
