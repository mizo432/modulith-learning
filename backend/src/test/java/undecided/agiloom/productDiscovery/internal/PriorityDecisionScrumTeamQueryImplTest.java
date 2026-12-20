package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.agiloom.productDiscovery.spi.Product;
import undecided.agiloom.productDiscovery.spi.ProductStatus;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@code PriorityDecisionScrumTeamQueryImpl} の単体テスト（UC-PR-008 優先順位を計算する）。
 *
 * <p>priorityDecision モジュールのポート（PriorityDecisionScrumTeamQuery）を、スクラムチームの正を持つ productDiscovery 側で実装する
 * （docs/plans/issue-1023-plan.md D3）。チームが属するプロダクトの ID だけを返し、チームやプロダクトそのものは渡さない。プロダクトが
 * 論理削除済みかどうかは役割の判定（PriorityDecisionRoleCheck）が扱うため、このポートは削除済みでもプロダクトの ID を返す。
 */
@Tag("small")
@DisplayName("PriorityDecisionScrumTeamQueryImplの単体テスト（UC-PR-008）")
class PriorityDecisionScrumTeamQueryImplTest {

  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(8001L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 16, 9, 0);

  private final ScrumTeamRepository scrumTeamRepository = mock(ScrumTeamRepository.class);
  private final PriorityDecisionScrumTeamQueryImpl query =
      new PriorityDecisionScrumTeamQueryImpl(scrumTeamRepository);

  private static ScrumTeam teamOfProduct(@Nullable LocalDateTime productDeletedAt) {
    Product product =
        Product.builder()
            .id(PRODUCT_ID)
            .name("プロダクトA")
            .description("UC-PR-008")
            .status(ProductStatus.ACTIVE)
            .createdAt(NOW)
            .updatedAt(NOW)
            .deletedAt(productDeletedAt)
            .build();
    return ScrumTeam.builder()
        .id(SCRUM_TEAM_ID)
        .name("チームA")
        .businessDomain("購買")
        .poEmployeeId(PO_ID)
        .memberEmployeeIds(List.of(PO_ID))
        .product(product)
        .createdAt(NOW)
        .updatedAt(NOW)
        .build();
  }

  @Test
  @DisplayName("チームが存在するとき、チームが属するプロダクトのIDを返す")
  void shouldReturnProductId() {
    when(scrumTeamRepository.findById(SCRUM_TEAM_ID)).thenReturn(Optional.of(teamOfProduct(null)));

    assertThat(query.findProductId(SCRUM_TEAM_ID)).contains(PRODUCT_ID);
  }

  @Test
  @DisplayName("チームが存在しないとき、空を返す（呼び出し側が404にする）")
  void shouldReturnEmptyWhenMissing() {
    when(scrumTeamRepository.findById(SCRUM_TEAM_ID)).thenReturn(Optional.empty());

    assertThat(query.findProductId(SCRUM_TEAM_ID)).isEmpty();
  }

  @Test
  @DisplayName("プロダクトが論理削除済みでも、プロダクトのIDを返す（404にせず、役割の判定で403にする、D3）")
  void shouldReturnProductIdEvenWhenProductDeleted() {
    when(scrumTeamRepository.findById(SCRUM_TEAM_ID)).thenReturn(Optional.of(teamOfProduct(NOW)));

    assertThat(query.findProductId(SCRUM_TEAM_ID)).contains(PRODUCT_ID);
  }
}
