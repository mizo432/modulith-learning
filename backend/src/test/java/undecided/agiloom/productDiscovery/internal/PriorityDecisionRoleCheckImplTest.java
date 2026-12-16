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
}
