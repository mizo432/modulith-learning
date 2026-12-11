package undecided.agiloom.productDiscovery.internal;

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
import undecided.agiloom.outcomeAdaptation.spi.ReviewScrumTeam;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ReviewScrumTeamQueryImplの単体テスト（UC-SR-003 制約1・2 に使うチーム構成）")
class ReviewScrumTeamQueryImplTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId STAKEHOLDER_ID = SnowflakeId.of(8004L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 9, 0);

  @Mock private ScrumTeamRepository scrumTeamRepository;

  private ReviewScrumTeamQueryImpl query;

  @BeforeEach
  void setUp() {
    query = new ReviewScrumTeamQueryImpl(scrumTeamRepository);
  }

  @Test
  @DisplayName("チームのPO・SM・メンバーの従業員IDを返す")
  void shouldReturnTeamComposition() {
    when(scrumTeamRepository.findById(TEAM_ID))
        .thenReturn(
            Optional.of(
                ScrumTeam.builder()
                    .id(TEAM_ID)
                    .name("チームA")
                    .businessDomain("購買")
                    .poEmployeeId(PO_ID)
                    .smEmployeeId(SM_ID)
                    .memberEmployeeIds(List.of(PO_ID, SM_ID, MEMBER_ID))
                    .stakeholderEmployeeIds(List.of(STAKEHOLDER_ID))
                    .createdAt(NOW)
                    .updatedAt(NOW)
                    .build()));

    assertThat(query.findById(TEAM_ID))
        .contains(
            new ReviewScrumTeam(TEAM_ID, PO_ID, SM_ID, List.of(PO_ID, SM_ID, MEMBER_ID)));
  }

  @Test
  @DisplayName("PO・SMが割り当てられていないチームは、PO・SMをnullとして返す")
  void shouldReturnNullForUnassignedPoAndSm() {
    when(scrumTeamRepository.findById(TEAM_ID))
        .thenReturn(
            Optional.of(
                ScrumTeam.builder()
                    .id(TEAM_ID)
                    .name("チームA")
                    .businessDomain("購買")
                    .memberEmployeeIds(List.of(MEMBER_ID))
                    .createdAt(NOW)
                    .updatedAt(NOW)
                    .build()));

    assertThat(query.findById(TEAM_ID))
        .contains(new ReviewScrumTeam(TEAM_ID, null, null, List.of(MEMBER_ID)));
  }

  @Test
  @DisplayName("チームが存在しないとき、空を返す")
  void shouldReturnEmptyWhenTeamMissing() {
    when(scrumTeamRepository.findById(TEAM_ID)).thenReturn(Optional.empty());

    assertThat(query.findById(TEAM_ID)).isEmpty();
  }
}
