package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import undecided.agiloom.requirementBacklog.spi.Decision;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("DecisionQueryServiceの単体テスト（UC-BL-022）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DecisionQueryServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId DECISION_ID = SnowflakeId.of(1000L);

  @Mock private DecisionRepository decisionRepository;

  private DecisionQueryService service;

  @BeforeEach
  void setUp() {
    service = new DecisionQueryService(decisionRepository);
  }

  private Decision decision(SnowflakeId id) {
    LocalDateTime now = LocalDateTime.now();
    return Decision.builder()
        .id(id)
        .scrumTeamId(TEAM_ID)
        .content("決定内容")
        .rationale("根拠")
        .deciderEmployeeId(SnowflakeId.of(200L))
        .recorderEmployeeId(SnowflakeId.of(100L))
        .createdAt(now)
        .updatedAt(now)
        .build();
  }

  @Test
  @DisplayName("チームの意思決定一覧を取得したとき、リポジトリの結果がそのまま返ること")
  void shouldReturnTeamDecisions() {
    List<Decision> decisions = List.of(decision(DECISION_ID), decision(SnowflakeId.of(1001L)));
    when(decisionRepository.findByScrumTeamId(TEAM_ID)).thenReturn(decisions);

    assertThat(service.findByScrumTeamId(TEAM_ID)).isEqualTo(decisions);
  }

  @Test
  @DisplayName("IDで取得したとき、対応する意思決定が返ること")
  void shouldFindById() {
    Decision decision = decision(DECISION_ID);
    when(decisionRepository.findById(DECISION_ID)).thenReturn(Optional.of(decision));

    assertThat(service.findById(DECISION_ID)).contains(decision);
  }
}
