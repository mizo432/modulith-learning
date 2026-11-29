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
import undecided.agiloom.requirementBacklog.spi.UndecidedItem;
import undecided.agiloom.requirementBacklog.spi.UndecidedItemCategory;
import undecided.agiloom.requirementBacklog.spi.UndecidedItemStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("未決定事項のDB連携（UC-BL-033/034/035）")
class UndecidedItemMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(833010L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(833011L);

  @Autowired private CreateUndecidedItemCommandService createService;
  @Autowired private UndecidedItemQueryService queryService;
  @Autowired private UndecidedItemRepository undecidedItemRepository;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private EntityManager entityManager;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("未決定事項テストチーム")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
  }

  private SnowflakeId createItem() {
    return createService.execute(
        CreateUndecidedItemCommand.builder()
            .scrumTeamId(TEAM_ID)
            .title("APIの認証方式")
            .category(UndecidedItemCategory.DESIGN)
            .details("OAuth2かAPIキーか未定")
            .actorEmployeeId(MEMBER_ID)
            .build());
  }

  @Test
  @DisplayName("登録した未決定事項が未決定状態でDBに保存され、一覧で取得できること")
  void shouldPersistAndList() {
    SnowflakeId id = createItem();
    entityManager.flush();
    entityManager.clear();

    List<UndecidedItem> items = queryService.findByScrumTeamId(TEAM_ID);
    assertThat(items).hasSize(1);
    UndecidedItem saved = items.get(0);
    assertThat(saved.getId()).isEqualTo(id);
    assertThat(saved.getStatus()).isEqualTo(UndecidedItemStatus.UNDECIDED);
    assertThat(saved.getCategory()).isEqualTo(UndecidedItemCategory.DESIGN);
    assertThat(saved.getTitle()).isEqualTo("APIの認証方式");
  }

  @Test
  @DisplayName("未決定事項を決定済みに変更したとき、決定内容がDBに記録されること")
  void shouldPersistDecision() {
    SnowflakeId id = createItem();
    UndecidedItem item = undecidedItemRepository.findById(id).orElseThrow();
    item.decide("OAuth2を採用する", LocalDateTime.now());
    undecidedItemRepository.save(item);
    entityManager.flush();
    entityManager.clear();

    UndecidedItem saved = undecidedItemRepository.findById(id).orElseThrow();
    assertThat(saved.getStatus()).isEqualTo(UndecidedItemStatus.DECIDED);
    assertThat(saved.getDecisionContent()).isEqualTo("OAuth2を採用する");
  }

  @Test
  @DisplayName("決定済みの未決定事項は却下に変更できないこと")
  void shouldRejectTransitionFromDecided() {
    SnowflakeId id = createItem();
    UndecidedItem item = undecidedItemRepository.findById(id).orElseThrow();
    item.decide("OAuth2を採用する", LocalDateTime.now());

    assertThatThrownBy(() -> item.reject("不要になった", LocalDateTime.now()))
        .isInstanceOf(IllegalStateException.class);
  }
}
