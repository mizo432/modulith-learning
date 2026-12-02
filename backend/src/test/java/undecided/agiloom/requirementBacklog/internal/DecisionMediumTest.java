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
import undecided.agiloom.requirementBacklog.spi.Decision;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("意思決定記録のDB連携（UC-BL-022）")
class DecisionMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(826010L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(826011L);
  private static final SnowflakeId DECIDER_ID = SnowflakeId.of(826012L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(826013L);

  @Autowired private RecordDecisionCommandService recordService;
  @Autowired private DecisionQueryService queryService;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private EntityManager entityManager;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("意思決定テストチーム")
            .poEmployeeId(PO_ID)
            .memberEmployeeIds(List.of(PO_ID, DECIDER_ID, MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
  }

  private RecordDecisionCommand command(SnowflakeId actor) {
    return RecordDecisionCommand.builder()
        .scrumTeamId(TEAM_ID)
        .content("APIはRESTに統一する")
        .rationale("現行はRPC形式で全てPOSTのため")
        .deciderEmployeeId(DECIDER_ID)
        .impactScope("API全体")
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("POが意思決定を記録したとき、DBに保存され一覧取得で取得できること")
  void shouldPersistAndReadDecision() {
    SnowflakeId decisionId = recordService.execute(command(PO_ID));
    entityManager.flush();
    entityManager.clear();

    List<Decision> decisions = queryService.findByScrumTeamId(TEAM_ID);
    assertThat(decisions).hasSize(1);
    Decision decision = decisions.get(0);
    assertThat(decision.getId()).isEqualTo(decisionId);
    assertThat(decision.getContent()).isEqualTo("APIはRESTに統一する");
    assertThat(decision.getRationale()).isEqualTo("現行はRPC形式で全てPOSTのため");
    assertThat(decision.getDeciderEmployeeId()).isEqualTo(DECIDER_ID);
    assertThat(decision.getImpactScope()).isEqualTo("API全体");
    assertThat(decision.getRecorderEmployeeId()).isEqualTo(PO_ID);

    assertThat(queryService.findById(decisionId)).contains(decision);
  }

  @Test
  @DisplayName("POでない従業員が意思決定を記録しようとしたとき、拒否されること")
  void shouldDenyNonPo() {
    assertThatThrownBy(() -> recordService.execute(command(MEMBER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
  }
}
