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
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@code QualityVerificationRoleCheckImpl} の単体テスト（UC-QL-001 関連アクター ACT-03 スクラムマスター・ACT-04 開発者）。
 *
 * <p>qualityVerification モジュールのポート（QualityVerificationRoleCheck）を、スクラムチームの正を持つ productDiscovery 側で実装する。
 * Definition of Done を定義できるのは対象チームの SM または開発者だけで、PO はメンバーに含まれていても含めない
 * （docs/plans/issue-1033-plan.md M4・D4）。開発者は ProductTeamRoles.isDeveloper（メンバーに含まれ PO でも SM でもない従業員）に従う。
 * チームが存在しない、またはチームのプロダクトが論理削除済みの場合は false（D7）。プロダクトの削除は、チームの関連（product）と
 * リポジトリのどちらから読んでも同じ結果になるよう、両方に用意する。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("QualityVerificationRoleCheckImplの単体テスト（UC-QL-001 SM・開発者のみ実行可）")
class QualityVerificationRoleCheckImplTest {

  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId TEAM_A_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId TEAM_B_ID = SnowflakeId.of(2002L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId DEVELOPER_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId OTHER_TEAM_DEVELOPER_ID = SnowflakeId.of(8004L);
  private static final SnowflakeId OTHER_TEAM_SM_ID = SnowflakeId.of(8005L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(8999L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 19, 9, 0);

  @Mock private ProductRepository productRepository;
  @Mock private ScrumTeamRepository scrumTeamRepository;

  private QualityVerificationRoleCheckImpl roleCheck;

  @BeforeEach
  void setUp() {
    roleCheck = new QualityVerificationRoleCheckImpl(productRepository, scrumTeamRepository);
  }

  private static Product product(boolean deleted) {
    return Product.builder()
        .id(PRODUCT_ID)
        .name("プロダクトA")
        .description("UC-QL-001")
        .status(ProductStatus.ACTIVE)
        .createdAt(NOW)
        .updatedAt(NOW)
        .deletedAt(deleted ? NOW : null)
        .build();
  }

  /** 指定した PO・SM・メンバーのチームをリポジトリから読める状態にする。 */
  private void givenTeam(
      SnowflakeId teamId,
      SnowflakeId poId,
      SnowflakeId smId,
      List<SnowflakeId> memberIds,
      boolean productDeleted) {
    Product product = product(productDeleted);
    ScrumTeam team =
        ScrumTeam.builder()
            .id(teamId)
            .name("チーム" + teamId.value())
            .businessDomain("購買")
            .poEmployeeId(poId)
            .smEmployeeId(smId)
            .memberEmployeeIds(memberIds)
            .product(product)
            .createdAt(NOW)
            .updatedAt(NOW)
            .build();
    when(scrumTeamRepository.findById(teamId)).thenReturn(Optional.of(team));
    when(productRepository.findById(PRODUCT_ID)).thenReturn(Optional.of(product));
    when(productRepository.findByIdAndDeletedAtIsNull(PRODUCT_ID))
        .thenReturn(productDeleted ? Optional.empty() : Optional.of(product));
  }

  /** PO・SM・開発者がそろい、PO・SM もメンバーに含むチーム A。 */
  private void givenStandardTeam(boolean productDeleted) {
    givenTeam(TEAM_A_ID, PO_ID, SM_ID, List.of(PO_ID, SM_ID, DEVELOPER_ID), productDeleted);
  }

  @Test
  @DisplayName("チームのSMはtrueを返す（ACT-03）")
  void shouldAllowScrumMaster() {
    givenStandardTeam(false);

    assertThat(roleCheck.isScrumMasterOrDeveloperOfTeam(TEAM_A_ID, SM_ID)).isTrue();
  }

  @Test
  @DisplayName("メンバーリストに含まれていないSMも、チームのSMとしてtrueを返す")
  void shouldAllowScrumMasterNotInMemberList() {
    givenTeam(TEAM_A_ID, PO_ID, SM_ID, List.of(DEVELOPER_ID), false);

    assertThat(roleCheck.isScrumMasterOrDeveloperOfTeam(TEAM_A_ID, SM_ID)).isTrue();
  }

  @Test
  @DisplayName("チームの開発者（PO・SMでないメンバー）はtrueを返す（ACT-04）")
  void shouldAllowDeveloper() {
    givenStandardTeam(false);

    assertThat(roleCheck.isScrumMasterOrDeveloperOfTeam(TEAM_A_ID, DEVELOPER_ID)).isTrue();
  }

  @Test
  @DisplayName("POはメンバーリストに含まれていてもfalseを返す（UCの関連アクターにPOは含まれない、M4）")
  void shouldRejectProductOwnerEvenIfMember() {
    givenStandardTeam(false);

    assertThat(roleCheck.isScrumMasterOrDeveloperOfTeam(TEAM_A_ID, PO_ID)).isFalse();
  }

  @Test
  @DisplayName("チームに関係のない従業員はfalseを返す")
  void shouldRejectOutsider() {
    givenStandardTeam(false);

    assertThat(roleCheck.isScrumMasterOrDeveloperOfTeam(TEAM_A_ID, OUTSIDER_ID)).isFalse();
  }

  @Test
  @DisplayName("別のチームのSM・開発者は、対象のチームについてはfalseを返す（チーム単位で判定する）")
  void shouldRejectMembersOfOtherTeam() {
    givenStandardTeam(false);
    givenTeam(
        TEAM_B_ID,
        OUTSIDER_ID,
        OTHER_TEAM_SM_ID,
        List.of(OTHER_TEAM_SM_ID, OTHER_TEAM_DEVELOPER_ID),
        false);

    assertThat(roleCheck.isScrumMasterOrDeveloperOfTeam(TEAM_A_ID, OTHER_TEAM_SM_ID)).isFalse();
    assertThat(roleCheck.isScrumMasterOrDeveloperOfTeam(TEAM_A_ID, OTHER_TEAM_DEVELOPER_ID))
        .isFalse();
    assertThat(roleCheck.isScrumMasterOrDeveloperOfTeam(TEAM_B_ID, OTHER_TEAM_SM_ID)).isTrue();
  }

  @Test
  @DisplayName("チームが存在しないときはfalseを返す（D7）")
  void shouldRejectWhenTeamNotFound() {
    when(scrumTeamRepository.findById(TEAM_A_ID)).thenReturn(Optional.empty());

    assertThat(roleCheck.isScrumMasterOrDeveloperOfTeam(TEAM_A_ID, SM_ID)).isFalse();
  }

  @Test
  @DisplayName("チームのプロダクトが論理削除済みのときは、SM・開発者でもfalseを返す（D7）")
  void shouldRejectWhenProductOfTeamDeleted() {
    givenStandardTeam(true);

    assertThat(roleCheck.isScrumMasterOrDeveloperOfTeam(TEAM_A_ID, SM_ID)).isFalse();
    assertThat(roleCheck.isScrumMasterOrDeveloperOfTeam(TEAM_A_ID, DEVELOPER_ID)).isFalse();
  }
}
