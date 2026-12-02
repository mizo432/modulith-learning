package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;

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
import undecided.agiloom.requirementBacklog.spi.StoryMapPersona;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("Story Map Persona設定のDB連携（UC-BL-023 Persona設定）")
class StoryMapPersonaMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(112810L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(112850L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(112811L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(112812L);
  private static final SnowflakeId PERSONA_ID_1 = SnowflakeId.of(112870L);
  private static final SnowflakeId PERSONA_ID_2 = SnowflakeId.of(112871L);

  @Autowired private StoryMapCommandService mapCommandService;
  @Autowired private StoryMapPersonaCommandService personaCommandService;
  @Autowired private StoryMapQueryService queryService;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private EntityManager entityManager;

  private SnowflakeId mapId;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Persona設定テストチーム")
            .poEmployeeId(PO_ID)
            .memberEmployeeIds(List.of(PO_ID, MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
    mapId =
        mapCommandService.execute(
            CreateStoryMapCommand.builder()
                .scrumTeamId(TEAM_ID)
                .productId(PRODUCT_ID)
                .mapName("Persona設定マップ")
                .actorEmployeeId(PO_ID)
                .build());
  }

  @Test
  @DisplayName("Personaを設定したとき、ツリーに含まれ、解除したとき含まれなくなること")
  void shouldSetAndRemovePersona() {
    personaCommandService.execute(
        SetStoryMapPersonaCommand.builder()
            .storyMapId(mapId)
            .personaId(PERSONA_ID_1)
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();
    entityManager.clear();

    StoryMapTreeData tree = queryService.getTree(mapId, MEMBER_ID);
    assertThat(tree.personas()).extracting(StoryMapPersona::getPersonaId).containsExactly(PERSONA_ID_1);

    personaCommandService.execute(
        RemoveStoryMapPersonaCommand.builder()
            .storyMapId(mapId)
            .personaId(PERSONA_ID_1)
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();
    entityManager.clear();

    assertThat(queryService.getTree(mapId, MEMBER_ID).personas()).isEmpty();
  }

  @Test
  @DisplayName("複数のPersonaを設定したとき、ツリーに設定順で全て含まれること")
  void shouldSetMultiplePersonasInOrder() {
    personaCommandService.execute(
        SetStoryMapPersonaCommand.builder()
            .storyMapId(mapId)
            .personaId(PERSONA_ID_1)
            .actorEmployeeId(PO_ID)
            .build());
    personaCommandService.execute(
        SetStoryMapPersonaCommand.builder()
            .storyMapId(mapId)
            .personaId(PERSONA_ID_2)
            .actorEmployeeId(PO_ID)
            .build());
    entityManager.flush();
    entityManager.clear();

    StoryMapTreeData tree = queryService.getTree(mapId, PO_ID);
    assertThat(tree.personas())
        .extracting(StoryMapPersona::getPersonaId)
        .containsExactly(PERSONA_ID_1, PERSONA_ID_2);
  }
}
