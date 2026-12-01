package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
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
import undecided.agiloom.requirementBacklog.spi.AcceptanceCriterion;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("受入条件のDB連携（UC-BL-015）")
class AcceptanceCriterionMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(821010L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(821011L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(821099L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(821020L);

  @Autowired private DefineAcceptanceCriterionCommandService defineService;
  @Autowired private AcceptanceCriterionQueryService queryService;
  @Autowired private BacklogItemRepository backlogItemRepository;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private EntityManager entityManager;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("受入条件テストチーム")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
    backlogItemRepository.save(
        BacklogItem.builder()
            .id(ITEM_ID)
            .title("対象項目")
            .creatorName("作成者")
            .scrumTeamId(TEAM_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build());
  }

  private DefineAcceptanceCriterionCommand command(String conditionName, SnowflakeId actor) {
    return DefineAcceptanceCriterionCommand.builder()
        .backlogItemId(ITEM_ID)
        .conditionName(conditionName)
        .description("説明の内容")
        .scenario("シナリオの内容")
        .expectedResult("期待結果の内容")
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("定義した受入条件が永続化され、項目IDで取得できること")
  void shouldPersistAndRead() {
    AcceptanceCriterion defined = defineService.execute(command("条件1", MEMBER_ID));
    entityManager.flush();
    entityManager.clear();

    List<AcceptanceCriterion> criteria = queryService.findByBacklogItemId(ITEM_ID);
    assertThat(criteria).hasSize(1);
    AcceptanceCriterion saved = criteria.get(0);
    assertThat(saved.getId()).isEqualTo(defined.getId());
    assertThat(saved.getConditionName()).isEqualTo("条件1");
    assertThat(saved.getDescription()).isEqualTo("説明の内容");
    assertThat(saved.getScenario()).isEqualTo("シナリオの内容");
    assertThat(saved.getExpectedResult()).isEqualTo("期待結果の内容");
  }

  @Test
  @DisplayName("同じ項目に2件定義したとき、一覧に2件が定義順に返ること")
  void shouldReturnMultipleInOrder() {
    defineService.execute(command("条件1", MEMBER_ID));
    defineService.execute(command("条件2", MEMBER_ID));
    entityManager.flush();
    entityManager.clear();

    List<AcceptanceCriterion> criteria = queryService.findByBacklogItemId(ITEM_ID);
    assertThat(criteria).hasSize(2);
    assertThat(criteria.get(0).getConditionName()).isEqualTo("条件1");
    assertThat(criteria.get(1).getConditionName()).isEqualTo("条件2");
  }

  @Test
  @DisplayName("チームメンバーでない従業員が定義したとき、例外となり永続化されないこと")
  void shouldDenyNonMember() {
    assertThatThrownBy(() -> defineService.execute(command("条件1", OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
    entityManager.flush();

    assertThat(queryService.findByBacklogItemId(ITEM_ID)).isEmpty();
  }
}
