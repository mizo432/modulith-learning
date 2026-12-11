package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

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
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ScrumTeamRoleCheckImplの単体テスト（UC-SR-001 制約3 PO/SMのみ実行可、UC-SR-002 チームメンバー判定）")
class ScrumTeamRoleCheckImplTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(8003L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 9, 0);

  @Mock private ScrumTeamRepository scrumTeamRepository;

  private ScrumTeamRoleCheckImpl roleCheck;

  @BeforeEach
  void setUp() {
    roleCheck = new ScrumTeamRoleCheckImpl(scrumTeamRepository);
  }

  private static ScrumTeam team(@Nullable SnowflakeId poId, @Nullable SnowflakeId smId) {
    return ScrumTeam.builder()
        .id(TEAM_ID)
        .name("チームA")
        .businessDomain("購買")
        .poEmployeeId(poId)
        .smEmployeeId(smId)
        .memberEmployeeIds(List.of(PO_ID, SM_ID, MEMBER_ID))
        .createdAt(NOW)
        .updatedAt(NOW)
        .build();
  }

  @Test
  @DisplayName("チームのPOはtrueを返す")
  void shouldAllowProductOwner() {
    when(scrumTeamRepository.findById(TEAM_ID)).thenReturn(Optional.of(team(PO_ID, SM_ID)));

    assertThat(roleCheck.isProductOwnerOrScrumMaster(TEAM_ID, PO_ID)).isTrue();
  }

  @Test
  @DisplayName("チームのSMはtrueを返す")
  void shouldAllowScrumMaster() {
    when(scrumTeamRepository.findById(TEAM_ID)).thenReturn(Optional.of(team(PO_ID, SM_ID)));

    assertThat(roleCheck.isProductOwnerOrScrumMaster(TEAM_ID, SM_ID)).isTrue();
  }

  @Test
  @DisplayName("PO/SMでないチームメンバーはfalseを返す")
  void shouldRejectOtherMember() {
    when(scrumTeamRepository.findById(TEAM_ID)).thenReturn(Optional.of(team(PO_ID, SM_ID)));

    assertThat(roleCheck.isProductOwnerOrScrumMaster(TEAM_ID, MEMBER_ID)).isFalse();
  }

  @Test
  @DisplayName("チームにPO/SMが未設定のとき、メンバーであってもfalseを返す")
  void shouldRejectWhenPoAndSmUnassigned() {
    when(scrumTeamRepository.findById(TEAM_ID)).thenReturn(Optional.of(team(null, null)));

    assertThat(roleCheck.isProductOwnerOrScrumMaster(TEAM_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("チームが存在しないとき、falseを返す")
  void shouldRejectWhenTeamMissing() {
    when(scrumTeamRepository.findById(TEAM_ID)).thenReturn(Optional.empty());

    assertThat(roleCheck.isProductOwnerOrScrumMaster(TEAM_ID, PO_ID)).isFalse();
  }

  // ---- isTeamMember（UC-SR-002、SR-02 制約1 準備は PO・SM・開発者のみ） ----

  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(8999L);

  private static ScrumTeam teamWithMembers(List<SnowflakeId> memberIds) {
    return ScrumTeam.builder()
        .id(TEAM_ID)
        .name("チームA")
        .businessDomain("購買")
        .poEmployeeId(PO_ID)
        .smEmployeeId(SM_ID)
        .memberEmployeeIds(memberIds)
        .createdAt(NOW)
        .updatedAt(NOW)
        .build();
  }

  @Test
  @DisplayName("PO/SMでないチームメンバー（開発者）はメンバーとしてtrueを返す")
  void isTeamMemberShouldAllowDeveloper() {
    when(scrumTeamRepository.findById(TEAM_ID))
        .thenReturn(Optional.of(teamWithMembers(List.of(PO_ID, SM_ID, MEMBER_ID))));

    assertThat(roleCheck.isTeamMember(TEAM_ID, MEMBER_ID)).isTrue();
  }

  @Test
  @DisplayName("メンバーリストに含まれていないPOも、チームのPOとしてtrueを返す")
  void isTeamMemberShouldAllowProductOwnerNotInMemberList() {
    when(scrumTeamRepository.findById(TEAM_ID))
        .thenReturn(Optional.of(teamWithMembers(List.of(MEMBER_ID))));

    assertThat(roleCheck.isTeamMember(TEAM_ID, PO_ID)).isTrue();
  }

  @Test
  @DisplayName("メンバーリストに含まれていないSMも、チームのSMとしてtrueを返す")
  void isTeamMemberShouldAllowScrumMasterNotInMemberList() {
    when(scrumTeamRepository.findById(TEAM_ID))
        .thenReturn(Optional.of(teamWithMembers(List.of(MEMBER_ID))));

    assertThat(roleCheck.isTeamMember(TEAM_ID, SM_ID)).isTrue();
  }

  @Test
  @DisplayName("チームのPO・SM・メンバーのいずれでもない従業員はfalseを返す")
  void isTeamMemberShouldRejectOutsider() {
    when(scrumTeamRepository.findById(TEAM_ID))
        .thenReturn(Optional.of(teamWithMembers(List.of(PO_ID, SM_ID, MEMBER_ID))));

    assertThat(roleCheck.isTeamMember(TEAM_ID, OUTSIDER_ID)).isFalse();
  }

  @Test
  @DisplayName("チームが存在しないとき、メンバー判定はfalseを返す")
  void isTeamMemberShouldRejectWhenTeamMissing() {
    when(scrumTeamRepository.findById(TEAM_ID)).thenReturn(Optional.empty());

    assertThat(roleCheck.isTeamMember(TEAM_ID, MEMBER_ID)).isFalse();
  }

  // ---- isProductOwner（UC-SR-008 制約2 POのみがフィードバックを分類できる） ----

  @Test
  @DisplayName("チームのPOはPO判定でtrueを返す")
  void isProductOwnerShouldAllowProductOwner() {
    when(scrumTeamRepository.findById(TEAM_ID)).thenReturn(Optional.of(team(PO_ID, SM_ID)));

    assertThat(roleCheck.isProductOwner(TEAM_ID, PO_ID)).isTrue();
  }

  @Test
  @DisplayName("チームのSMはPO判定でfalseを返す（PO/SM判定と区別する）")
  void isProductOwnerShouldRejectScrumMaster() {
    when(scrumTeamRepository.findById(TEAM_ID)).thenReturn(Optional.of(team(PO_ID, SM_ID)));

    assertThat(roleCheck.isProductOwner(TEAM_ID, SM_ID)).isFalse();
  }

  @Test
  @DisplayName("PO/SMでないチームメンバー（開発者）はPO判定でfalseを返す")
  void isProductOwnerShouldRejectDeveloper() {
    when(scrumTeamRepository.findById(TEAM_ID)).thenReturn(Optional.of(team(PO_ID, SM_ID)));

    assertThat(roleCheck.isProductOwner(TEAM_ID, MEMBER_ID)).isFalse();
  }

  @Test
  @DisplayName("チームにPOが未設定のとき、メンバーリストに含まれる従業員でもPO判定はfalseを返す")
  void isProductOwnerShouldRejectWhenProductOwnerUnassigned() {
    when(scrumTeamRepository.findById(TEAM_ID)).thenReturn(Optional.of(team(null, SM_ID)));

    assertThat(roleCheck.isProductOwner(TEAM_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("チームが存在しないとき、PO判定はfalseを返す")
  void isProductOwnerShouldRejectWhenTeamMissing() {
    when(scrumTeamRepository.findById(TEAM_ID)).thenReturn(Optional.empty());

    assertThat(roleCheck.isProductOwner(TEAM_ID, PO_ID)).isFalse();
  }
}
