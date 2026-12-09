package undecided.agiloom.sprintExecution.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.sprintExecution.internal.query.ImpedimentQueryService;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("障害参照の統合テスト（UC-SP-011）")
class ViewImpedimentMediumTest {

  private static final LocalDateTime BASE = LocalDateTime.of(2026, 12, 1, 9, 0);

  @Autowired private ImpedimentQueryService impedimentQueryService;
  @Autowired private ImpedimentRepository impedimentRepository;
  @Autowired private SprintRepository sprintRepository;
  @Autowired private EntityManager entityManager;

  private long nextId = 960_000L;

  @BeforeEach
  void setUp() {
    impedimentRepository.deleteAll();
  }

  private SnowflakeId createSprint(@Nullable LocalDateTime deletedAt) {
    long raw = nextId++;
    SnowflakeId id = SnowflakeId.of(raw);
    sprintRepository.save(
        Sprint.builder()
            .id(id)
            .productId(SnowflakeId.of(raw + 500_000L))
            .sprintNumber(1)
            .title("Sprint 1")
            .status(SprintStatus.ACTIVE)
            .teamId(SnowflakeId.of(2000L))
            .createdAt(BASE)
            .updatedAt(BASE)
            .deletedAt(deletedAt)
            .build());
    return id;
  }

  private SnowflakeId createImpediment(
      SnowflakeId sprintId,
      String title,
      LocalDateTime createdAt,
      @Nullable LocalDateTime deletedAt) {
    SnowflakeId id = SnowflakeId.of(nextId++);
    impedimentRepository.save(
        Impediment.create(
            id,
            sprintId,
            title,
            "阻害要因",
            null,
            null,
            ImpedimentStatus.NEW,
            null,
            createdAt,
            createdAt,
            deletedAt));
    return id;
  }

  private void flushAndClear() {
    entityManager.flush();
    entityManager.clear();
  }

  @Test
  @DisplayName("一覧は対象スプリントの未削除の障害を登録日時・IDの昇順で返す")
  void shouldListImpedimentsInRegistrationOrder() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId otherSprintId = createSprint(null);
    SnowflakeId later = createImpediment(sprintId, "後に登録", BASE.plusHours(2), null);
    SnowflakeId earlier = createImpediment(sprintId, "先に登録", BASE.plusHours(1), null);
    SnowflakeId sameTime = createImpediment(sprintId, "同時刻", BASE.plusHours(2), null);
    createImpediment(sprintId, "削除済み", BASE, BASE.plusHours(3));
    createImpediment(otherSprintId, "別スプリント", BASE, null);
    flushAndClear();

    List<Impediment> result = impedimentQueryService.findAllBySprintId(sprintId);

    assertThat(result).extracting(Impediment::getId).containsExactly(earlier, later, sameTime);
  }

  @Test
  @DisplayName("障害が無いスプリントの一覧は空である")
  void shouldReturnEmptyList() {
    SnowflakeId sprintId = createSprint(null);
    flushAndClear();

    assertThat(impedimentQueryService.findAllBySprintId(sprintId)).isEmpty();
  }

  @Test
  @DisplayName("存在しない・論理削除済みのスプリントの一覧はEntityNotFoundExceptionになる")
  void shouldThrowWhenSprintMissingOrDeleted() {
    SnowflakeId deletedSprintId = createSprint(BASE);
    flushAndClear();

    assertThatThrownBy(() -> impedimentQueryService.findAllBySprintId(SnowflakeId.of(999_999L)))
        .isInstanceOf(EntityNotFoundException.class);
    assertThatThrownBy(() -> impedimentQueryService.findAllBySprintId(deletedSprintId))
        .isInstanceOf(EntityNotFoundException.class);
  }

  @Test
  @DisplayName("詳細はDBに保存された障害の内容を返す")
  void shouldGetImpediment() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId id = createImpediment(sprintId, "テスト環境がダウンしている", BASE, null);
    flushAndClear();

    Impediment found = impedimentQueryService.getBySprintIdAndId(sprintId, id);

    assertThat(found.getId()).isEqualTo(id);
    assertThat(found.getSprintId()).isEqualTo(sprintId);
    assertThat(found.getTitle()).isEqualTo("テスト環境がダウンしている");
    assertThat(found.getDescription()).isEqualTo("阻害要因");
    assertThat(found.getStatus()).isEqualTo(ImpedimentStatus.NEW);
    assertThat(found.getCreatedAt()).isEqualTo(BASE);
    assertThat(found.getVersion()).isZero();
  }

  @Test
  @DisplayName("論理削除済み・別スプリント・存在しない障害の詳細はEntityNotFoundExceptionになる")
  void shouldThrowWhenImpedimentNotVisible() {
    SnowflakeId sprintId = createSprint(null);
    SnowflakeId otherSprintId = createSprint(null);
    SnowflakeId deleted = createImpediment(sprintId, "削除済み", BASE, BASE.plusHours(1));
    SnowflakeId other = createImpediment(otherSprintId, "別スプリント", BASE, null);
    flushAndClear();

    assertThatThrownBy(() -> impedimentQueryService.getBySprintIdAndId(sprintId, deleted))
        .isInstanceOf(EntityNotFoundException.class);
    assertThatThrownBy(() -> impedimentQueryService.getBySprintIdAndId(sprintId, other))
        .isInstanceOf(EntityNotFoundException.class);
    assertThatThrownBy(
            () -> impedimentQueryService.getBySprintIdAndId(sprintId, SnowflakeId.of(999_998L)))
        .isInstanceOf(EntityNotFoundException.class);
  }
}
