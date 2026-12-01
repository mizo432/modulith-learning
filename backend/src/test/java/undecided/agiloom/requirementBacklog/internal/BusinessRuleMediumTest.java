package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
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
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("業務ルールのDB連携（UC-BL-014）")
class BusinessRuleMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(820010L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(820011L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(820099L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(820020L);

  @Autowired private RegisterBusinessRuleCommandService registerService;
  @Autowired private BacklogItemRepository backlogItemRepository;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private EntityManager entityManager;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("業務ルールテストチーム")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
    backlogItemRepository.save(
        BacklogItem.builder()
            .id(ITEM_ID)
            .title("対象項目")
            .creatorName("作成者")
            .scrumTeamId(TEAM_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build());
  }

  private RegisterBusinessRuleCommand command(String content, SnowflakeId actor) {
    return RegisterBusinessRuleCommand.builder()
        .backlogItemId(ITEM_ID)
        .content(content)
        .exception("例外の内容")
        .acceptanceCriteria("受入条件の内容")
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("登録した業務ルールがDBに保存され、読み戻せること")
  void shouldPersistAndReadBusinessRule() {
    registerService.execute(command("業務ルールの内容", MEMBER_ID));
    entityManager.flush();
    entityManager.clear();

    BacklogItem reloaded = backlogItemRepository.findById(ITEM_ID).orElseThrow();
    assertThat(reloaded.getBusinessRuleContent()).isEqualTo("業務ルールの内容");
    assertThat(reloaded.getBusinessRuleException()).isEqualTo("例外の内容");
    assertThat(reloaded.getBusinessRuleAcceptanceCriteria()).isEqualTo("受入条件の内容");
  }

  @Test
  @DisplayName("再登録したとき、業務ルールが新しい内容で上書きされること")
  void shouldOverwriteBusinessRule() {
    registerService.execute(command("最初の内容", MEMBER_ID));
    registerService.execute(command("新しい内容", MEMBER_ID));
    entityManager.flush();
    entityManager.clear();

    BacklogItem reloaded = backlogItemRepository.findById(ITEM_ID).orElseThrow();
    assertThat(reloaded.getBusinessRuleContent()).isEqualTo("新しい内容");
  }

  @Test
  @DisplayName("チームメンバーでない利用者が登録したとき、拒否されること")
  void shouldDenyNonMember() {
    assertThatThrownBy(() -> registerService.execute(command("業務ルールの内容", OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
  }
}
