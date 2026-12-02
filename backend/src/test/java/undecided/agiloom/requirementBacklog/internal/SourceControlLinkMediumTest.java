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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemSourceControlLink;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Transactional
@DisplayName("ソース管理情報の関連付けのDB連携（UC-BL-025）")
class SourceControlLinkMediumTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(828010L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(828011L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(828020L);

  @Autowired private LinkSourceControlInfoCommandService linkService;
  @Autowired private UnlinkSourceControlInfoCommandService unlinkService;
  @Autowired private SourceControlLinkQueryService queryService;
  @Autowired private BacklogItemRepository backlogItemRepository;
  @Autowired private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Autowired private BacklogItemSourceControlLinkRepository linkRepository;
  @Autowired private EntityManager entityManager;

  @BeforeEach
  void setUp() {
    scrumTeamSubsetRepository.save(
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("ソース管理テストチーム")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build());
    backlogItemRepository.save(
        BacklogItem.builder()
            .id(ITEM_ID)
            .title("関連付け先の項目")
            .creatorName("作成者")
            .scrumTeamId(TEAM_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build());
  }

  private LinkSourceControlInfoCommand linkCommand() {
    return LinkSourceControlInfoCommand.builder()
        .backlogItemId(ITEM_ID)
        .linkType(SourceControlLinkType.PULL_REQUEST)
        .identifier("123")
        .url("https://github.com/example/repo/pull/123")
        .title("feat: 機能追加")
        .actorEmployeeId(MEMBER_ID)
        .build();
  }

  @Test
  @DisplayName("関連付けたリンクがDBに保存され、一覧取得で参照でき、解除すると消えること")
  void shouldPersistReadAndUnlink() {
    SnowflakeId linkId = linkService.execute(linkCommand());
    entityManager.flush();
    entityManager.clear();

    BacklogItemSourceControlLinksResponse response = queryService.getLinks(ITEM_ID, MEMBER_ID);
    assertThat(response.getLinks()).hasSize(1);
    SourceControlLinkResponse link = response.getLinks().get(0);
    assertThat(link.getLinkId()).isEqualTo(linkId);
    assertThat(link.getLinkType()).isEqualTo(SourceControlLinkType.PULL_REQUEST);
    assertThat(link.getLinkTypeLabel()).isEqualTo("プルリクエスト");
    assertThat(link.getIdentifier()).isEqualTo("123");
    assertThat(link.getUrl()).isEqualTo("https://github.com/example/repo/pull/123");
    assertThat(link.getTitle()).isEqualTo("feat: 機能追加");
    assertThat(link.getLinkedBy()).isEqualTo(MEMBER_ID);

    unlinkService.execute(
        UnlinkSourceControlInfoCommand.builder()
            .backlogItemId(ITEM_ID)
            .linkId(linkId)
            .actorEmployeeId(MEMBER_ID)
            .build());
    entityManager.flush();
    entityManager.clear();

    assertThat(queryService.getLinks(ITEM_ID, MEMBER_ID).getLinks()).isEmpty();
  }

  @Test
  @DisplayName("同じ項目・種別・識別子のリンクを直接保存しようとしたとき、ユニーク制約で失敗すること")
  void shouldRejectDuplicateByUniqueConstraint() {
    linkRepository.save(
        BacklogItemSourceControlLink.builder()
            .id(SnowflakeId.of(828900L))
            .backlogItemId(ITEM_ID)
            .linkType(SourceControlLinkType.COMMIT)
            .identifier("abc1234")
            .linkedBy(MEMBER_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build());
    entityManager.flush();

    linkRepository.save(
        BacklogItemSourceControlLink.builder()
            .id(SnowflakeId.of(828901L))
            .backlogItemId(ITEM_ID)
            .linkType(SourceControlLinkType.COMMIT)
            .identifier("abc1234")
            .linkedBy(MEMBER_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build());

    assertThatThrownBy(() -> entityManager.flush())
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
