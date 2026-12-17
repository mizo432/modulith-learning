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
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@code PriorityDecisionRoleCheckImpl} の単体テスト（UC-PR-001 関連アクター ACT-02 プロダクトオーナー）。
 *
 * <p>priorityDecision モジュールのポート（PriorityDecisionRoleCheck）を、プロダクトとスクラムチームの正を持つ productDiscovery 側で
 * 実装する。判定は ReleasePlanningRoleCheckImpl の isProductOwner と同じく、未削除のプロダクトのいずれかのチームの PO であるかで行う。
 * プロダクトのチームは、リポジトリ（findByProductId）とプロダクトの関連（scrumTeams）のどちらから読んでも同じ結果になるよう、両方に
 * 同じチームを用意する。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("PriorityDecisionRoleCheckImplの単体テスト（UC-PR-001 POのみ実行可）")
class PriorityDecisionRoleCheckImplTest {

  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId TEAM_A_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId TEAM_B_ID = SnowflakeId.of(2002L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(8999L);
  private static final SnowflakeId OTHER_TEAM_DEVELOPER_ID = SnowflakeId.of(8004L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 16, 9, 0);

  @Mock private ProductRepository productRepository;
  @Mock private ScrumTeamRepository scrumTeamRepository;

  private PriorityDecisionRoleCheckImpl roleCheck;

  @BeforeEach
  void setUp() {
    roleCheck = new PriorityDecisionRoleCheckImpl(productRepository, scrumTeamRepository);
  }

  private static ScrumTeam team(
      SnowflakeId teamId,
      @Nullable SnowflakeId poId,
      @Nullable SnowflakeId smId,
      List<SnowflakeId> memberIds) {
    return ScrumTeam.builder()
        .id(teamId)
        .name("チーム" + teamId.value())
        .businessDomain("購買")
        .poEmployeeId(poId)
        .smEmployeeId(smId)
        .memberEmployeeIds(memberIds)
        .createdAt(NOW)
        .updatedAt(NOW)
        .build();
  }

  /** PO・SM・開発者がそろい、PO・SM もメンバーに含むチーム。 */
  private static ScrumTeam standardTeam() {
    return team(TEAM_A_ID, PO_ID, SM_ID, List.of(PO_ID, SM_ID, DEVELOPER_ID));
  }

  private void givenProduct(boolean deleted, List<ScrumTeam> teams) {
    Product product =
        Product.builder()
            .id(PRODUCT_ID)
            .name("プロダクトA")
            .description("UC-PR-001")
            .status(ProductStatus.ACTIVE)
            .scrumTeams(teams)
            .createdAt(NOW)
            .updatedAt(NOW)
            .deletedAt(deleted ? NOW : null)
            .build();
    when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.of(product));
    when(productRepository.findByIdAndDeletedAtIsNull(PRODUCT_ID))
        .thenReturn(deleted ? Optional.empty() : Optional.of(product));
    when(scrumTeamRepository.findByProductId(PRODUCT_ID)).thenReturn(teams);
  }

  private void givenActiveProduct(ScrumTeam... teams) {
    givenProduct(false, List.of(teams));
  }

  @Test
  @DisplayName("プロダクトのチームのPOはtrueを返す（ACT-02）")
  void shouldAllowProductOwner() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, PO_ID)).isTrue();
  }

  @Test
  @DisplayName("メンバーリストに含まれていないPOも、チームのPOとしてtrueを返す")
  void shouldAllowProductOwnerNotInMemberList() {
    givenActiveProduct(team(TEAM_A_ID, PO_ID, SM_ID, List.of(DEVELOPER_ID)));

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, PO_ID)).isTrue();
  }

  @Test
  @DisplayName("チームが複数あるとき、2つ目のチームのPOもtrueを返す（いずれかのチームで判定する）")
  void shouldAllowProductOwnerOfSecondTeam() {
    givenActiveProduct(standardTeam(), team(TEAM_B_ID, OUTSIDER_ID, null, List.of(OUTSIDER_ID)));

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, OUTSIDER_ID)).isTrue();
  }

  @Test
  @DisplayName("開発者（PO・SMでないメンバー）はfalseを返す（ACT-04は評価基準を定義できない）")
  void shouldRejectDeveloper() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, DEVELOPER_ID)).isFalse();
  }

  @Test
  @DisplayName("SMはメンバーリストに含まれていてもfalseを返す（ACT-03は評価基準を定義できない）")
  void shouldRejectScrumMaster() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, SM_ID)).isFalse();
  }

  @Test
  @DisplayName("プロダクトのどのチームにも属さない従業員はfalseを返す")
  void shouldRejectOutsider() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, OUTSIDER_ID)).isFalse();
  }

  @Test
  @DisplayName("チームのないプロダクトではfalseを返す")
  void shouldRejectWhenProductHasNoTeam() {
    givenActiveProduct();

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("論理削除済みのプロダクトでは、チームのPOでもfalseを返す")
  void shouldRejectWhenProductDeleted() {
    givenProduct(true, List.of(standardTeam()));

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("存在しないプロダクトではfalseを返す")
  void shouldRejectWhenProductMissing() {
    when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.empty());
    when(productRepository.findByIdAndDeletedAtIsNull(PRODUCT_ID)).thenReturn(Optional.empty());
    when(scrumTeamRepository.findByProductId(PRODUCT_ID)).thenReturn(List.of());

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, PO_ID)).isFalse();
  }

  // ---- チーム単位の PO の判定（UC-PR-004 価値を評価する、docs/plans/issue-1019-plan.md D4） ----
  // 要求項目（バックログアイテム）はチームの ID だけを持つため、チームの PO であるかで判定する。プロダクト単位の判定と同じく、
  // 論理削除済みのプロダクトのチームでは false にする。プロダクトの削除は、チームの関連（product）とリポジトリのどちらから読んでも
  // 同じ結果になるよう、両方に用意する。

  /** プロダクトに属するチーム（PO・SM・開発者がそろう）をリポジトリから読める状態にし、そのチームを返す。 */
  private ScrumTeam givenTeamOfProduct(SnowflakeId teamId, SnowflakeId poId, boolean deleted) {
    Product product =
        Product.builder()
            .id(PRODUCT_ID)
            .name("プロダクトA")
            .description("UC-PR-004")
            .status(ProductStatus.ACTIVE)
            .createdAt(NOW)
            .updatedAt(NOW)
            .deletedAt(deleted ? NOW : null)
            .build();
    ScrumTeam team =
        ScrumTeam.builder()
            .id(teamId)
            .name("チーム" + teamId.value())
            .businessDomain("購買")
            .poEmployeeId(poId)
            .smEmployeeId(SM_ID)
            .memberEmployeeIds(List.of(poId, SM_ID, DEVELOPER_ID))
            .product(product)
            .createdAt(NOW)
            .updatedAt(NOW)
            .build();
    when(scrumTeamRepository.findById(teamId)).thenReturn(Optional.of(team));
    when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.of(product));
    when(productRepository.findByIdAndDeletedAtIsNull(PRODUCT_ID))
        .thenReturn(deleted ? Optional.empty() : Optional.of(product));
    return team;
  }

  @Test
  @DisplayName("チーム単位: 未削除のプロダクトのチームのPOはtrueを返す（UC-PR-004 ACT-02）")
  void shouldAllowProductOwnerOfTeam() {
    givenTeamOfProduct(TEAM_A_ID, PO_ID, false);

    assertThat(roleCheck.isProductOwnerOfTeam(TEAM_A_ID, PO_ID)).isTrue();
  }

  @Test
  @DisplayName("チーム単位: SM・開発者・チーム外の従業員はfalseを返す（PO だけに許す）")
  void shouldRejectOtherEmployeesOfTeam() {
    givenTeamOfProduct(TEAM_A_ID, PO_ID, false);

    assertThat(roleCheck.isProductOwnerOfTeam(TEAM_A_ID, SM_ID)).isFalse();
    assertThat(roleCheck.isProductOwnerOfTeam(TEAM_A_ID, DEVELOPER_ID)).isFalse();
    assertThat(roleCheck.isProductOwnerOfTeam(TEAM_A_ID, OUTSIDER_ID)).isFalse();
  }

  @Test
  @DisplayName("チーム単位: 別のチームのPOは、対象のチームではfalseを返す（要求項目の所属チームで判定する）")
  void shouldRejectProductOwnerOfAnotherTeam() {
    givenTeamOfProduct(TEAM_A_ID, PO_ID, false);
    givenTeamOfProduct(TEAM_B_ID, OUTSIDER_ID, false);

    assertThat(roleCheck.isProductOwnerOfTeam(TEAM_B_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("チーム単位: 存在しないチームではfalseを返す")
  void shouldRejectWhenTeamMissing() {
    when(scrumTeamRepository.findById(TEAM_A_ID)).thenReturn(Optional.empty());

    assertThat(roleCheck.isProductOwnerOfTeam(TEAM_A_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("チーム単位: 論理削除済みのプロダクトのチームでは、チームのPOでもfalseを返す（isProductOwner と同じ扱い）")
  void shouldRejectWhenProductOfTeamDeleted() {
    givenTeamOfProduct(TEAM_A_ID, PO_ID, true);

    assertThat(roleCheck.isProductOwnerOfTeam(TEAM_A_ID, PO_ID)).isFalse();
  }

  // ---- チーム単位の PO または開発者の判定（UC-PR-006 リスクを評価する、ACT-02・ACT-04、docs/plans/issue-1021-plan.md） ----
  // 開発者は、ReleasePlanningRoleCheckImpl と同じく「メンバーに含まれ、PO でも SM でもない従業員」とする。SM（ACT-03）は
  // UC-PR-006 のアクターでないため、メンバーとして登録されていても許可しない。チーム単位の PO の判定と同じく、論理削除済みの
  // プロダクトのチームでは false にする。

  @Test
  @DisplayName("チーム単位のPOまたは開発者: 未削除のプロダクトのチームのPOはtrueを返す（UC-PR-006 ACT-02）")
  void shouldAllowProductOwnerForRiskEvaluation() {
    givenTeamOfProduct(TEAM_A_ID, PO_ID, false);

    assertThat(roleCheck.isProductOwnerOrDeveloperOfTeam(TEAM_A_ID, PO_ID)).isTrue();
  }

  @Test
  @DisplayName("チーム単位のPOまたは開発者: 未削除のプロダクトのチームの開発者（PO・SMでないメンバー）はtrueを返す（UC-PR-006 ACT-04）")
  void shouldAllowDeveloperForRiskEvaluation() {
    givenTeamOfProduct(TEAM_A_ID, PO_ID, false);

    assertThat(roleCheck.isProductOwnerOrDeveloperOfTeam(TEAM_A_ID, DEVELOPER_ID)).isTrue();
  }

  @Test
  @DisplayName("チーム単位のPOまたは開発者: メンバーリストに含まれていないPOも、チームのPOとしてtrueを返す")
  void shouldAllowProductOwnerNotInMemberListForRiskEvaluation() {
    Product product =
        Product.builder()
            .id(PRODUCT_ID)
            .name("プロダクトA")
            .description("UC-PR-006")
            .status(ProductStatus.ACTIVE)
            .createdAt(NOW)
            .updatedAt(NOW)
            .build();
    ScrumTeam team =
        ScrumTeam.builder()
            .id(TEAM_A_ID)
            .name("チームA")
            .businessDomain("購買")
            .poEmployeeId(PO_ID)
            .smEmployeeId(SM_ID)
            .memberEmployeeIds(List.of(DEVELOPER_ID))
            .product(product)
            .createdAt(NOW)
            .updatedAt(NOW)
            .build();
    when(scrumTeamRepository.findById(TEAM_A_ID)).thenReturn(Optional.of(team));
    when(productRepository.findByIdAndDeletedAtIsNull(PRODUCT_ID)).thenReturn(Optional.of(product));

    assertThat(roleCheck.isProductOwnerOrDeveloperOfTeam(TEAM_A_ID, PO_ID)).isTrue();
  }

  @Test
  @DisplayName("チーム単位のPOまたは開発者: SM（メンバーリストに含まれていても）とチーム外の従業員はfalseを返す（ACT-03はUC-PR-006のアクターでない）")
  void shouldRejectScrumMasterAndOutsiderForRiskEvaluation() {
    givenTeamOfProduct(TEAM_A_ID, PO_ID, false);

    assertThat(roleCheck.isProductOwnerOrDeveloperOfTeam(TEAM_A_ID, SM_ID)).isFalse();
    assertThat(roleCheck.isProductOwnerOrDeveloperOfTeam(TEAM_A_ID, OUTSIDER_ID)).isFalse();
  }

  @Test
  @DisplayName("チーム単位のPOまたは開発者: 別のチームのPOは、対象のチームではfalseを返す（要求項目の所属チームで判定する）")
  void shouldRejectProductOwnerOfAnotherTeamForRiskEvaluation() {
    givenTeamOfProduct(TEAM_A_ID, PO_ID, false);
    givenTeamOfProduct(TEAM_B_ID, OUTSIDER_ID, false);

    assertThat(roleCheck.isProductOwnerOrDeveloperOfTeam(TEAM_B_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("チーム単位のPOまたは開発者: 存在しないチームではfalseを返す")
  void shouldRejectWhenTeamMissingForRiskEvaluation() {
    when(scrumTeamRepository.findById(TEAM_A_ID)).thenReturn(Optional.empty());

    assertThat(roleCheck.isProductOwnerOrDeveloperOfTeam(TEAM_A_ID, PO_ID)).isFalse();
    assertThat(roleCheck.isProductOwnerOrDeveloperOfTeam(TEAM_A_ID, DEVELOPER_ID)).isFalse();
  }

  @Test
  @DisplayName("チーム単位のPOまたは開発者: 論理削除済みのプロダクトのチームでは、チームのPOでも開発者でもfalseを返す（isProductOwnerOfTeam と同じ扱い）")
  void shouldRejectWhenProductOfTeamDeletedForRiskEvaluation() {
    givenTeamOfProduct(TEAM_A_ID, PO_ID, true);

    assertThat(roleCheck.isProductOwnerOrDeveloperOfTeam(TEAM_A_ID, PO_ID)).isFalse();
    assertThat(roleCheck.isProductOwnerOrDeveloperOfTeam(TEAM_A_ID, DEVELOPER_ID)).isFalse();
  }

  // ---- チーム単位の開発者の判定（UC-PR-007 コストを見積もる、ACT-04、docs/plans/issue-1022-plan.md M2） ----
  // コスト見積りは開発者だけに許す。開発者は、ProductTeamRoles.isDeveloper と同じく「メンバーに含まれ、PO でも SM でもない従業員」
  // とする。PO（ACT-02）と SM（ACT-03）は UC-PR-007 のアクターでないため、メンバーとして登録されていても許可しない。チーム単位の
  // ほかの判定と同じく、論理削除済みのプロダクトのチームでは false にする。

  @Test
  @DisplayName("チーム単位の開発者: 未削除のプロダクトのチームの開発者（PO・SMでないメンバー）はtrueを返す（UC-PR-007 ACT-04）")
  void shouldAllowDeveloperForCostEstimation() {
    givenTeamOfProduct(TEAM_A_ID, PO_ID, false);

    assertThat(roleCheck.isDeveloperOfTeam(TEAM_A_ID, DEVELOPER_ID)).isTrue();
  }

  @Test
  @DisplayName("チーム単位の開発者: チームのPO（メンバーリストに含まれていても）・SM（メンバーリストに含まれていても）・チーム外の従業員はfalseを返す（M2）")
  void shouldRejectProductOwnerScrumMasterAndOutsiderForCostEstimation() {
    givenTeamOfProduct(TEAM_A_ID, PO_ID, false);

    assertThat(roleCheck.isDeveloperOfTeam(TEAM_A_ID, PO_ID)).isFalse();
    assertThat(roleCheck.isDeveloperOfTeam(TEAM_A_ID, SM_ID)).isFalse();
    assertThat(roleCheck.isDeveloperOfTeam(TEAM_A_ID, OUTSIDER_ID)).isFalse();
  }

  @Test
  @DisplayName("チーム単位の開発者: 別のチームの開発者は、対象のチームではfalseを返す（要求項目の所属チームで判定する）")
  void shouldRejectDeveloperOfAnotherTeamForCostEstimation() {
    givenTeamOfProduct(TEAM_A_ID, PO_ID, false);
    ScrumTeam teamB =
        team(TEAM_B_ID, OUTSIDER_ID, SM_ID, List.of(OUTSIDER_ID, SM_ID, OTHER_TEAM_DEVELOPER_ID));
    when(scrumTeamRepository.findById(TEAM_B_ID)).thenReturn(Optional.of(teamB));

    assertThat(roleCheck.isDeveloperOfTeam(TEAM_A_ID, OTHER_TEAM_DEVELOPER_ID)).isFalse();
  }

  @Test
  @DisplayName("チーム単位の開発者: 存在しないチームではfalseを返す")
  void shouldRejectWhenTeamMissingForCostEstimation() {
    when(scrumTeamRepository.findById(TEAM_A_ID)).thenReturn(Optional.empty());

    assertThat(roleCheck.isDeveloperOfTeam(TEAM_A_ID, DEVELOPER_ID)).isFalse();
  }

  @Test
  @DisplayName("チーム単位の開発者: 論理削除済みのプロダクトのチームでは、チームの開発者でもfalseを返す（isProductOwnerOfTeam と同じ扱い）")
  void shouldRejectWhenProductOfTeamDeletedForCostEstimation() {
    givenTeamOfProduct(TEAM_A_ID, PO_ID, true);

    assertThat(roleCheck.isDeveloperOfTeam(TEAM_A_ID, DEVELOPER_ID)).isFalse();
  }
}
