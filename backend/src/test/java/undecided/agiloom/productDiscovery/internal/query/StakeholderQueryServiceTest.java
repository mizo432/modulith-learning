package undecided.agiloom.productDiscovery.internal.query;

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
import org.springframework.data.domain.Sort;
import undecided.agiloom.productDiscovery.internal.StakeholderRepository;
import undecided.agiloom.productDiscovery.spi.Stakeholder;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("StakeholderQueryServiceのテスト")
class StakeholderQueryServiceTest {

  private static final Sort EXPECTED_SORT =
      Sort.by(Sort.Order.desc("registeredAt"), Sort.Order.desc("id"));

  @Mock private StakeholderRepository stakeholderRepository;

  private StakeholderQueryService service;

  @BeforeEach
  void setUp() {
    service = new StakeholderQueryService(stakeholderRepository);
  }

  private Stakeholder stakeholder(long id, String impactScope, String contactMethod) {
    return Stakeholder.builder()
        .id(SnowflakeId.of(id))
        .name("ステークホルダー" + id)
        .impactScope(impactScope)
        .contactMethod(contactMethod)
        .registeredAt(LocalDateTime.of(2026, 12, 9, 10, 0))
        .updatedAt(LocalDateTime.of(2026, 12, 9, 10, 0))
        .build();
  }

  @Test
  @DisplayName("IDを指定したとき、findByIdで該当のステークホルダーを返す")
  void shouldFindById() {
    Stakeholder stakeholder = stakeholder(1L, "PART", "CHAT");
    when(stakeholderRepository.findById(SnowflakeId.of(1L))).thenReturn(Optional.of(stakeholder));

    assertThat(service.findById(SnowflakeId.of(1L))).contains(stakeholder);
  }

  @Test
  @DisplayName("条件を指定しないとき、全件を登録日時→IDの降順で返す")
  void shouldSearchAllWhenNoCondition() {
    List<Stakeholder> stakeholders =
        List.of(stakeholder(2L, "ALL", "MAIL"), stakeholder(1L, "PART", "CHAT"));
    when(stakeholderRepository.findAll(EXPECTED_SORT)).thenReturn(stakeholders);

    assertThat(service.search(null, null)).isEqualTo(stakeholders);
  }

  @Test
  @DisplayName("影響範囲のみ指定したとき、その影響範囲のステークホルダーを登録日時→IDの降順で返す")
  void shouldSearchByImpactScope() {
    List<Stakeholder> stakeholders = List.of(stakeholder(3L, "PART", "CHAT"));
    when(stakeholderRepository.findByImpactScope("PART", EXPECTED_SORT)).thenReturn(stakeholders);

    assertThat(service.search("PART", null)).isEqualTo(stakeholders);
  }

  @Test
  @DisplayName("連絡方法のみ指定したとき、その連絡方法のステークホルダーを登録日時→IDの降順で返す")
  void shouldSearchByContactMethod() {
    List<Stakeholder> stakeholders = List.of(stakeholder(4L, null, "MAIL"));
    when(stakeholderRepository.findByContactMethod("MAIL", EXPECTED_SORT))
        .thenReturn(stakeholders);

    assertThat(service.search(null, "MAIL")).isEqualTo(stakeholders);
  }

  @Test
  @DisplayName("影響範囲と連絡方法を指定したとき、両方に合致するステークホルダーを登録日時→IDの降順で返す")
  void shouldSearchByImpactScopeAndContactMethod() {
    List<Stakeholder> stakeholders = List.of(stakeholder(5L, "ALL", "CHAT"));
    when(stakeholderRepository.findByImpactScopeAndContactMethod("ALL", "CHAT", EXPECTED_SORT))
        .thenReturn(stakeholders);

    assertThat(service.search("ALL", "CHAT")).isEqualTo(stakeholders);
  }
}
