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
@DisplayName("リファインメント完了のDB連携（UC-BL-018）")
class RefinementMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(823010L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(823011L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(823099L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(823020L);

  @Autowired private CompleteBacklogRefinementCommandService completeService;
  @Autowired private BacklogItemRepository backlogItemRepository;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private EntityManager entityManager;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("リファインメントテストチーム")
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

  private CompleteBacklogRefinementCommand command(SnowflakeId actor) {
    return CompleteBacklogRefinementCommand.builder()
        .backlogItemId(ITEM_ID)
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("完了したリファインメントの日時がDBに保存され、読み戻せること")
  void shouldPersistRefinedAt() {
    completeService.execute(command(MEMBER_ID));
    entityManager.flush();
    entityManager.clear();

    BacklogItem reloaded = backlogItemRepository.findById(ITEM_ID).orElseThrow();
    assertThat(reloaded.getRefinedAt()).isNotNull();
  }

  @Test
  @DisplayName("再度完了したとき、リファインメント完了日時が更新されること")
  void shouldUpdateRefinedAtOnSecondCompletion() {
    completeService.execute(command(MEMBER_ID));
    entityManager.flush();
    LocalDateTime first = backlogItemRepository.findById(ITEM_ID).orElseThrow().getRefinedAt();

    completeService.execute(command(MEMBER_ID));
    entityManager.flush();
    entityManager.clear();

    BacklogItem reloaded = backlogItemRepository.findById(ITEM_ID).orElseThrow();
    assertThat(reloaded.getRefinedAt()).isNotNull();
    assertThat(reloaded.getRefinedAt()).isAfterOrEqualTo(first);
  }

  @Test
  @DisplayName("チームメンバーでない利用者が完了しようとしたとき、拒否されること")
  void shouldDenyNonMember() {
    assertThatThrownBy(() -> completeService.execute(command(OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
  }
}
