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
 * {@code ReleasePlanningRoleCheckImpl} の単体テスト（UC-AD-001 関連アクター ACT-02 PO・ACT-04 開発チーム）。
 *
 * <p>プロダクトのチームは、リポジトリ（findByProductId）とプロダクトの関連（scrumTeams）のどちらから読んでも同じ結果になるよう、
 * 両方に同じチームを用意する。論理削除済みのプロダクトは、未削除だけを返す照会では見つからず、ID だけの照会では見つかる状態にする。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("ReleasePlanningRoleCheckImplの単体テスト（UC-AD-001 PO・開発者のみ実行可）")
class ReleasePlanningRoleCheckImplTest {

  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId TEAM_A_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId TEAM_B_ID = SnowflakeId.of(2002L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(8999L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 13, 9, 0);

  @Mock private ProductRepository productRepository;
  @Mock private ScrumTeamRepository scrumTeamRepository;

  private ReleasePlanningRoleCheckImpl roleCheck;

  @BeforeEach
  void setUp() {
    roleCheck = new ReleasePlanningRoleCheckImpl(productRepository, scrumTeamRepository);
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
            .description("UC-AD-001")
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

    assertThat(roleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, PO_ID)).isTrue();
  }

  @Test
  @DisplayName("メンバーリストに含まれていないPOも、チームのPOとしてtrueを返す")
  void shouldAllowProductOwnerNotInMemberList() {
    givenActiveProduct(team(TEAM_A_ID, PO_ID, SM_ID, List.of(DEVELOPER_ID)));

    assertThat(roleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, PO_ID)).isTrue();
  }

  @Test
  @DisplayName("プロダクトのチームの開発者（PO・SMでないメンバー）はtrueを返す（ACT-04）")
  void shouldAllowDeveloper() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, DEVELOPER_ID)).isTrue();
  }

  @Test
  @DisplayName("SMはメンバーリストに含まれていてもfalseを返す（ACT-03はUC-AD-001のアクターでない）")
  void shouldRejectScrumMasterInMemberList() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, SM_ID)).isFalse();
  }

  @Test
  @DisplayName("メンバーリストに含まれていないSMもfalseを返す")
  void shouldRejectScrumMasterNotInMemberList() {
    givenActiveProduct(team(TEAM_A_ID, PO_ID, SM_ID, List.of(PO_ID, DEVELOPER_ID)));

    assertThat(roleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, SM_ID)).isFalse();
  }

  @Test
  @DisplayName("プロダクトのどのチームにも属さない従業員はfalseを返す")
  void shouldRejectOutsider() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, OUTSIDER_ID)).isFalse();
  }

  @Test
  @DisplayName("チームが複数あるとき、2つ目のチームのPOもtrueを返す（いずれかのチームで判定する）")
  void shouldAllowProductOwnerOfSecondTeam() {
    givenActiveProduct(
        standardTeam(), team(TEAM_B_ID, OUTSIDER_ID, null, List.of(OUTSIDER_ID)));

    assertThat(roleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, OUTSIDER_ID)).isTrue();
  }

  @Test
  @DisplayName("あるチームのSMでも、別のチームの開発者であればtrueを返す")
  void shouldAllowScrumMasterWhoIsDeveloperOfAnotherTeam() {
    givenActiveProduct(
        standardTeam(), team(TEAM_B_ID, PO_ID, OUTSIDER_ID, List.of(OUTSIDER_ID, SM_ID)));

    assertThat(roleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, SM_ID)).isTrue();
  }

  @Test
  @DisplayName("チームのないプロダクトではfalseを返す")
  void shouldRejectWhenProductHasNoTeam() {
    givenActiveProduct();

    assertThat(roleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("論理削除済みのプロダクトでは、チームのPOでもfalseを返す")
  void shouldRejectWhenProductDeleted() {
    givenProduct(true, List.of(standardTeam()));

    assertThat(roleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("存在しないプロダクトではfalseを返す")
  void shouldRejectWhenProductMissing() {
    when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.empty());
    when(productRepository.findByIdAndDeletedAtIsNull(PRODUCT_ID)).thenReturn(Optional.empty());
    when(scrumTeamRepository.findByProductId(PRODUCT_ID)).thenReturn(List.of());

    assertThat(roleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, PO_ID)).isFalse();
  }

  // ---- isDeveloper（UC-AD-007 デプロイを実行する、BUC-AD-03 制約2: デプロイの実行は開発者のみ） ----

  @Test
  @DisplayName("isDeveloper: プロダクトのチームの開発者（PO・SMでないメンバー）はtrueを返す（ACT-04）")
  void isDeveloperShouldAllowDeveloper() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isDeveloper(PRODUCT_ID, DEVELOPER_ID)).isTrue();
  }

  @Test
  @DisplayName("isDeveloper: チームのPOは、メンバーリストに含まれていてもfalseを返す（ACT-02 は UC-AD-007 のアクターでない）")
  void isDeveloperShouldRejectProductOwnerInMemberList() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isDeveloper(PRODUCT_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("isDeveloper: メンバーリストに含まれていないPOもfalseを返す")
  void isDeveloperShouldRejectProductOwnerNotInMemberList() {
    givenActiveProduct(team(TEAM_A_ID, PO_ID, SM_ID, List.of(DEVELOPER_ID)));

    assertThat(roleCheck.isDeveloper(PRODUCT_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("isDeveloper: SMはメンバーリストに含まれていてもfalseを返す")
  void isDeveloperShouldRejectScrumMaster() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isDeveloper(PRODUCT_ID, SM_ID)).isFalse();
  }

  @Test
  @DisplayName("isDeveloper: プロダクトのどのチームにも属さない従業員はfalseを返す")
  void isDeveloperShouldRejectOutsider() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isDeveloper(PRODUCT_ID, OUTSIDER_ID)).isFalse();
  }

  @Test
  @DisplayName("isDeveloper: あるチームのPOでも、別のチームの開発者であればtrueを返す（いずれかのチームで判定する）")
  void isDeveloperShouldAllowProductOwnerWhoIsDeveloperOfAnotherTeam() {
    givenActiveProduct(
        standardTeam(), team(TEAM_B_ID, OUTSIDER_ID, SM_ID, List.of(OUTSIDER_ID, PO_ID)));

    assertThat(roleCheck.isDeveloper(PRODUCT_ID, PO_ID)).isTrue();
  }

  @Test
  @DisplayName("isDeveloper: チームのないプロダクトではfalseを返す")
  void isDeveloperShouldRejectWhenProductHasNoTeam() {
    givenActiveProduct();

    assertThat(roleCheck.isDeveloper(PRODUCT_ID, DEVELOPER_ID)).isFalse();
  }

  @Test
  @DisplayName("isDeveloper: 論理削除済みのプロダクトでは、チームの開発者でもfalseを返す")
  void isDeveloperShouldRejectWhenProductDeleted() {
    givenProduct(true, List.of(standardTeam()));

    assertThat(roleCheck.isDeveloper(PRODUCT_ID, DEVELOPER_ID)).isFalse();
  }

  @Test
  @DisplayName("isDeveloper: 存在しないプロダクトではfalseを返す")
  void isDeveloperShouldRejectWhenProductMissing() {
    when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.empty());
    when(productRepository.findByIdAndDeletedAtIsNull(PRODUCT_ID)).thenReturn(Optional.empty());
    when(scrumTeamRepository.findByProductId(PRODUCT_ID)).thenReturn(List.of());

    assertThat(roleCheck.isDeveloper(PRODUCT_ID, DEVELOPER_ID)).isFalse();
  }

  // ---- isProductOwner（UC-AD-010 成功指標を定義する、BUC-AD-05 制約2: 成功指標の定義・更新は PO のみ） ----

  @Test
  @DisplayName("isProductOwner: プロダクトのチームのPOはtrueを返す（ACT-02）")
  void isProductOwnerShouldAllowProductOwner() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, PO_ID)).isTrue();
  }

  @Test
  @DisplayName("isProductOwner: メンバーリストに含まれていないPOも、チームのPOとしてtrueを返す")
  void isProductOwnerShouldAllowProductOwnerNotInMemberList() {
    givenActiveProduct(team(TEAM_A_ID, PO_ID, SM_ID, List.of(DEVELOPER_ID)));

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, PO_ID)).isTrue();
  }

  @Test
  @DisplayName("isProductOwner: 開発者（PO・SMでないメンバー）はfalseを返す（ACT-04 は成功指標を定義できない）")
  void isProductOwnerShouldRejectDeveloper() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, DEVELOPER_ID)).isFalse();
  }

  @Test
  @DisplayName("isProductOwner: SMはメンバーリストに含まれていてもfalseを返す")
  void isProductOwnerShouldRejectScrumMaster() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, SM_ID)).isFalse();
  }

  @Test
  @DisplayName("isProductOwner: プロダクトのどのチームにも属さない従業員はfalseを返す")
  void isProductOwnerShouldRejectOutsider() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, OUTSIDER_ID)).isFalse();
  }

  @Test
  @DisplayName("isProductOwner: チームが複数あるとき、2つ目のチームのPOもtrueを返す（いずれかのチームで判定する）")
  void isProductOwnerShouldAllowProductOwnerOfSecondTeam() {
    givenActiveProduct(
        standardTeam(), team(TEAM_B_ID, OUTSIDER_ID, null, List.of(OUTSIDER_ID)));

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, OUTSIDER_ID)).isTrue();
  }

  @Test
  @DisplayName("isProductOwner: チームのないプロダクトではfalseを返す")
  void isProductOwnerShouldRejectWhenProductHasNoTeam() {
    givenActiveProduct();

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("isProductOwner: 論理削除済みのプロダクトでは、チームのPOでもfalseを返す")
  void isProductOwnerShouldRejectWhenProductDeleted() {
    givenProduct(true, List.of(standardTeam()));

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("isProductOwner: 存在しないプロダクトではfalseを返す")
  void isProductOwnerShouldRejectWhenProductMissing() {
    when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.empty());
    when(productRepository.findByIdAndDeletedAtIsNull(PRODUCT_ID)).thenReturn(Optional.empty());
    when(scrumTeamRepository.findByProductId(PRODUCT_ID)).thenReturn(List.of());

    assertThat(roleCheck.isProductOwner(PRODUCT_ID, PO_ID)).isFalse();
  }

  // ---- isScrumMasterOrDeveloper（UC-AD-017 レトロスペクティブを記録する、ACT-03 SM・ACT-04 開発者、BUC-AD-08） ----

  @Test
  @DisplayName("isScrumMasterOrDeveloper: プロダクトのチームのSMはtrueを返す（ACT-03）")
  void isScrumMasterOrDeveloperShouldAllowScrumMaster() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, SM_ID)).isTrue();
  }

  @Test
  @DisplayName("isScrumMasterOrDeveloper: メンバーリストに含まれていないSMも、チームのSMとしてtrueを返す")
  void isScrumMasterOrDeveloperShouldAllowScrumMasterNotInMemberList() {
    givenActiveProduct(team(TEAM_A_ID, PO_ID, SM_ID, List.of(PO_ID, DEVELOPER_ID)));

    assertThat(roleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, SM_ID)).isTrue();
  }

  @Test
  @DisplayName("isScrumMasterOrDeveloper: プロダクトのチームの開発者（PO・SMでないメンバー）はtrueを返す（ACT-04）")
  void isScrumMasterOrDeveloperShouldAllowDeveloper() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, DEVELOPER_ID)).isTrue();
  }

  @Test
  @DisplayName("isScrumMasterOrDeveloper: チームのPOは、メンバーリストに含まれていてもfalseを返す（ACT-02 は UC-AD-017 のアクターでない）")
  void isScrumMasterOrDeveloperShouldRejectProductOwnerInMemberList() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("isScrumMasterOrDeveloper: メンバーリストに含まれていないPOもfalseを返す")
  void isScrumMasterOrDeveloperShouldRejectProductOwnerNotInMemberList() {
    givenActiveProduct(team(TEAM_A_ID, PO_ID, SM_ID, List.of(DEVELOPER_ID)));

    assertThat(roleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("isScrumMasterOrDeveloper: プロダクトのどのチームにも属さない従業員はfalseを返す")
  void isScrumMasterOrDeveloperShouldRejectOutsider() {
    givenActiveProduct(standardTeam());

    assertThat(roleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, OUTSIDER_ID)).isFalse();
  }

  @Test
  @DisplayName("isScrumMasterOrDeveloper: チームが複数あるとき、2つ目のチームのSMもtrueを返す（いずれかのチームで判定する）")
  void isScrumMasterOrDeveloperShouldAllowScrumMasterOfSecondTeam() {
    givenActiveProduct(standardTeam(), team(TEAM_B_ID, null, OUTSIDER_ID, List.of()));

    assertThat(roleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, OUTSIDER_ID)).isTrue();
  }

  @Test
  @DisplayName("isScrumMasterOrDeveloper: あるチームのPOでも、別のチームの開発者であればtrueを返す（いずれかのチームで判定する）")
  void isScrumMasterOrDeveloperShouldAllowProductOwnerWhoIsDeveloperOfAnotherTeam() {
    givenActiveProduct(
        standardTeam(), team(TEAM_B_ID, OUTSIDER_ID, SM_ID, List.of(OUTSIDER_ID, PO_ID)));

    assertThat(roleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, PO_ID)).isTrue();
  }

  @Test
  @DisplayName("isScrumMasterOrDeveloper: チームのないプロダクトではfalseを返す")
  void isScrumMasterOrDeveloperShouldRejectWhenProductHasNoTeam() {
    givenActiveProduct();

    assertThat(roleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, SM_ID)).isFalse();
  }

  @Test
  @DisplayName("isScrumMasterOrDeveloper: 論理削除済みのプロダクトでは、チームのSMでもfalseを返す")
  void isScrumMasterOrDeveloperShouldRejectWhenProductDeleted() {
    givenProduct(true, List.of(standardTeam()));

    assertThat(roleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, SM_ID)).isFalse();
  }

  @Test
  @DisplayName("isScrumMasterOrDeveloper: 存在しないプロダクトではfalseを返す")
  void isScrumMasterOrDeveloperShouldRejectWhenProductMissing() {
    when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.empty());
    when(productRepository.findByIdAndDeletedAtIsNull(PRODUCT_ID)).thenReturn(Optional.empty());
    when(scrumTeamRepository.findByProductId(PRODUCT_ID)).thenReturn(List.of());

    assertThat(roleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, SM_ID)).isFalse();
  }
}
