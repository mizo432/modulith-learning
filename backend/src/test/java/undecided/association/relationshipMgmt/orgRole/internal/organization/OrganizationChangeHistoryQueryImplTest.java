package undecided.association.relationshipMgmt.orgRole.internal.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import undecided.association.relationshipMgmt.orgRole.spi.OrganizationChangeHistory;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link OrganizationChangeHistoryQueryImpl} の単体テストです。 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("OrganizationChangeHistoryQueryImplの単体テスト")
class OrganizationChangeHistoryQueryImplTest {

  @Mock private OrganizationChangeHistoryRepository historyRepository;

  @InjectMocks private OrganizationChangeHistoryQueryImpl historyQuery;

  @Test
  @DisplayName("検索をリポジトリへ委譲すること")
  void shouldDelegateSearchToRepository() {
    SnowflakeId organizationId = SnowflakeId.of(1L);
    LocalDateTime from = LocalDateTime.of(2026, 12, 1, 0, 0);
    LocalDateTime to = LocalDateTime.of(2026, 12, 31, 23, 59);
    OrganizationChangeHistory history =
        new OrganizationChangeHistory(
            SnowflakeId.of(10L),
            organizationId,
            "組織A",
            OrganizationChangeHistory.CHANGE_TYPE_UPDATE,
            LocalDateTime.of(2026, 12, 5, 19, 30),
            null,
            "組織情報を更新しました");
    when(historyRepository.findAll(any(Specification.class), any(Sort.class)))
        .thenReturn(List.of(history));

    List<OrganizationChangeHistory> result = historyQuery.search(organizationId, "UPDATE", from, to);

    assertThat(result).containsExactly(history);
    verify(historyRepository).findAll(any(Specification.class), any(Sort.class));
  }
}
