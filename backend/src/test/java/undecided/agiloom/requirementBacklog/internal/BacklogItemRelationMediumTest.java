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
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelationType;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("要求の関連設定のDB連携（UC-BL-021）")
class BacklogItemRelationMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(825010L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(825011L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(825099L);
  private static final SnowflakeId ITEM_A = SnowflakeId.of(825020L);
  private static final SnowflakeId ITEM_B = SnowflakeId.of(825021L);

  @Autowired private AddBacklogItemRelationCommandService addService;
  @Autowired private RemoveBacklogItemRelationCommandService removeService;
  @Autowired private BacklogItemRelationQueryService queryService;
  @Autowired private BacklogItemRepository backlogItemRepository;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private EntityManager entityManager;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("関連テストチーム")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
    backlogItemRepository.save(
        BacklogItem.builder()
            .id(ITEM_A)
            .title("関連元の項目")
            .creatorName("作成者")
            .scrumTeamId(TEAM_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build());
    backlogItemRepository.save(
        BacklogItem.builder()
            .id(ITEM_B)
            .title("関連先の項目")
            .creatorName("作成者")
            .scrumTeamId(TEAM_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build());
  }

  private AddBacklogItemRelationCommand addCommand(SnowflakeId actor) {
    return AddBacklogItemRelationCommand.builder()
        .sourceItemId(ITEM_A)
        .targetItemId(ITEM_B)
        .relationType(BacklogItemRelationType.SIMILAR)
        .description("似ている要求")
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("関連を設定して取得したとき、DBに保存された関連が両方向から返ること")
  void shouldPersistAndReadRelation() {
    SnowflakeId relationId = addService.execute(addCommand(MEMBER_ID));
    entityManager.flush();
    entityManager.clear();

    BacklogItemRelationsResponse sourceView = queryService.getRelations(ITEM_A);
    assertThat(sourceView.getRelations()).hasSize(1);
    BacklogItemRelationResponse relation = sourceView.getRelations().get(0);
    assertThat(relation.getRelationId()).isEqualTo(relationId);
    assertThat(relation.getRelatedItemId()).isEqualTo(ITEM_B);
    assertThat(relation.getRelatedItemTitle()).isEqualTo("関連先の項目");
    assertThat(relation.getRelationType()).isEqualTo(BacklogItemRelationType.SIMILAR);
    assertThat(relation.getDescription()).isEqualTo("似ている要求");
    assertThat(relation.isOutgoing()).isTrue();

    BacklogItemRelationsResponse targetView = queryService.getRelations(ITEM_B);
    assertThat(targetView.getRelations()).hasSize(1);
    assertThat(targetView.getRelations().get(0).getRelatedItemId()).isEqualTo(ITEM_A);
    assertThat(targetView.getRelations().get(0).isOutgoing()).isFalse();
  }

  @Test
  @DisplayName("関連を削除したとき、取得結果から消えること")
  void shouldRemoveRelation() {
    SnowflakeId relationId = addService.execute(addCommand(MEMBER_ID));
    entityManager.flush();

    removeService.execute(
        RemoveBacklogItemRelationCommand.builder()
            .backlogItemId(ITEM_A)
            .relationId(relationId)
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();
    entityManager.clear();

    assertThat(queryService.getRelations(ITEM_A).getRelations()).isEmpty();
  }

  @Test
  @DisplayName("チームメンバーでない利用者が関連を設定しようとしたとき、拒否されること")
  void shouldDenyNonMember() {
    assertThatThrownBy(() -> addService.execute(addCommand(OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
  }
}
