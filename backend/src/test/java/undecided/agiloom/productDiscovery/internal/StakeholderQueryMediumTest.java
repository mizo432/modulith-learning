package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.productDiscovery.internal.command.RegisterStakeholderCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterStakeholderCommandService;
import undecided.agiloom.productDiscovery.internal.query.StakeholderQueryService;
import undecided.agiloom.productDiscovery.spi.Stakeholder;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("ステークホルダー参照の統合テスト")
class StakeholderQueryMediumTest {

  @Autowired private RegisterStakeholderCommandService registerStakeholderCommandService;
  @Autowired private StakeholderQueryService stakeholderQueryService;
  @Autowired private StakeholderRepository stakeholderRepository;

  @BeforeEach
  void setUp() {
    stakeholderRepository.deleteAll();
  }

  private void saveStakeholder(
      long id,
      String name,
      String impactScope,
      String contactMethod,
      LocalDateTime registeredAt) {
    stakeholderRepository.saveAndFlush(
        Stakeholder.builder()
            .id(SnowflakeId.of(id))
            .name(name)
            .impactScope(impactScope)
            .contactMethod(contactMethod)
            .registeredAt(registeredAt)
            .updatedAt(registeredAt)
            .build());
  }

  @Test
  @DisplayName("ステークホルダーを登録したとき、IDで詳細を参照できる")
  void shouldFindById() {
    SnowflakeId id =
        registerStakeholderCommandService.execute(
            RegisterStakeholderCommand.builder()
                .name("佐藤花子")
                .organization("営業部")
                .interest("納期")
                .impactScope("PART")
                .contactMethod("CHAT")
                .build());

    Stakeholder found = stakeholderQueryService.findById(id).orElseThrow();
    assertThat(found.getName()).isEqualTo("佐藤花子");
    assertThat(found.getOrganization()).isEqualTo("営業部");
    assertThat(found.getInterest()).isEqualTo("納期");
    assertThat(found.getImpactScope()).isEqualTo("PART");
    assertThat(found.getContactMethod()).isEqualTo("CHAT");
  }

  @Test
  @DisplayName("存在しないIDを参照したとき、空を返す")
  void shouldReturnEmptyWhenMissing() {
    assertThat(stakeholderQueryService.findById(SnowflakeId.of(1L))).isEmpty();
  }

  @Test
  @DisplayName("条件なしで一覧を参照したとき、登録日時の降順（同時刻はIDの降順）で全件を返す")
  void shouldSearchAllNewestFirst() {
    LocalDateTime base = LocalDateTime.of(2026, 12, 9, 10, 0);
    saveStakeholder(101L, "古い人", "PART", "CHAT", base);
    saveStakeholder(102L, "新しい人", "ALL", "MAIL", base.plusHours(1));
    saveStakeholder(103L, "同時刻でIDが大きい人", null, "CHAT", base);

    assertThat(stakeholderQueryService.search(null, null))
        .extracting(Stakeholder::getName)
        .containsExactly("新しい人", "同時刻でIDが大きい人", "古い人");
  }

  @Test
  @DisplayName("影響範囲・連絡方法で絞り込んだとき、条件に合致するステークホルダーだけを返す")
  void shouldSearchByImpactScopeAndContactMethod() {
    LocalDateTime base = LocalDateTime.of(2026, 12, 9, 10, 0);
    saveStakeholder(201L, "部分・チャット", "PART", "CHAT", base);
    saveStakeholder(202L, "部分・メール", "PART", "MAIL", base.plusMinutes(1));
    saveStakeholder(203L, "全体・チャット", "ALL", "CHAT", base.plusMinutes(2));
    saveStakeholder(204L, "影響範囲なし・チャット", null, "CHAT", base.plusMinutes(3));

    assertThat(stakeholderQueryService.search("PART", null))
        .extracting(Stakeholder::getName)
        .containsExactly("部分・メール", "部分・チャット");
    assertThat(stakeholderQueryService.search(null, "CHAT"))
        .extracting(Stakeholder::getName)
        .containsExactly("影響範囲なし・チャット", "全体・チャット", "部分・チャット");
    assertThat(stakeholderQueryService.search("PART", "CHAT"))
        .extracting(Stakeholder::getName)
        .containsExactly("部分・チャット");
    assertThat(stakeholderQueryService.search("ALL", "MAIL")).isEmpty();
  }
}
