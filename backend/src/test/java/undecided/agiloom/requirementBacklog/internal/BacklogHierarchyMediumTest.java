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
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("バックログ階層のDB連携（UC-BL-011）")
class BacklogHierarchyMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(819010L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(819011L);
  private static final SnowflakeId PARENT_ID = SnowflakeId.of(819020L);
  private static final SnowflakeId CHILD_ID = SnowflakeId.of(819021L);
  private static final SnowflakeId GRANDCHILD_ID = SnowflakeId.of(819022L);

  @Autowired private SetBacklogHierarchyCommandService setService;
  @Autowired private RemoveBacklogHierarchyCommandService removeService;
  @Autowired private BacklogHierarchyQueryService queryService;
  @Autowired private BacklogItemRepository backlogItemRepository;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private EntityManager entityManager;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("階層テストチーム")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
    saveItem(PARENT_ID, "親項目");
    saveItem(CHILD_ID, "子項目");
    saveItem(GRANDCHILD_ID, "孫項目");
  }

  private void saveItem(SnowflakeId id, String title) {
    backlogItemRepository.save(
        BacklogItem.builder()
            .id(id)
            .title(title)
            .creatorName("作成者")
            .scrumTeamId(TEAM_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build());
  }

  @Test
  @DisplayName("設定した階層がDBに保存され、親子とlevelが参照できること")
  void shouldPersistAndReadHierarchy() {
    setService.execute(
        SetBacklogHierarchyCommand.builder()
            .parentItemId(PARENT_ID)
            .childItemIds(List.of(CHILD_ID))
            .actorEmployeeId(MEMBER_ID)
            .build());
    setService.execute(
        SetBacklogHierarchyCommand.builder()
            .parentItemId(CHILD_ID)
            .childItemIds(List.of(GRANDCHILD_ID))
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();
    entityManager.clear();

    BacklogHierarchyResponse childView = queryService.getHierarchy(CHILD_ID);
    assertThat(childView.getParent()).isNotNull();
    assertThat(childView.getParent().getItemId()).isEqualTo(PARENT_ID);
    assertThat(childView.getParent().getTitle()).isEqualTo("親項目");
    assertThat(childView.getParent().getLevel()).isEqualTo(1);
    assertThat(childView.getChildren()).hasSize(1);
    assertThat(childView.getChildren().get(0).getItemId()).isEqualTo(GRANDCHILD_ID);
    assertThat(childView.getChildren().get(0).getLevel()).isEqualTo(3);
  }

  @Test
  @DisplayName("解除した階層がDBから削除され、サブツリーのlevelが再計算されること")
  void shouldRemoveAndRecalculate() {
    setService.execute(
        SetBacklogHierarchyCommand.builder()
            .parentItemId(PARENT_ID)
            .childItemIds(List.of(CHILD_ID))
            .actorEmployeeId(MEMBER_ID)
            .build());
    setService.execute(
        SetBacklogHierarchyCommand.builder()
            .parentItemId(CHILD_ID)
            .childItemIds(List.of(GRANDCHILD_ID))
            .actorEmployeeId(MEMBER_ID)
            .build());
    removeService.execute(
        RemoveBacklogHierarchyCommand.builder()
            .parentItemId(PARENT_ID)
            .childItemId(CHILD_ID)
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();
    entityManager.clear();

    BacklogHierarchyResponse childView = queryService.getHierarchy(CHILD_ID);
    assertThat(childView.getParent()).isNull();
    assertThat(childView.getChildren()).hasSize(1);
    assertThat(childView.getChildren().get(0).getLevel()).isEqualTo(2);
  }

  @Test
  @DisplayName("循環する階層を設定したとき、拒否されること")
  void shouldRejectCircularHierarchy() {
    setService.execute(
        SetBacklogHierarchyCommand.builder()
            .parentItemId(PARENT_ID)
            .childItemIds(List.of(CHILD_ID))
            .actorEmployeeId(MEMBER_ID)
            .build());

    assertThatThrownBy(
            () ->
                setService.execute(
                    SetBacklogHierarchyCommand.builder()
                        .parentItemId(CHILD_ID)
                        .childItemIds(List.of(PARENT_ID))
                        .actorEmployeeId(MEMBER_ID)
                        .build()))
        .isInstanceOf(IllegalStateException.class);
  }
}
