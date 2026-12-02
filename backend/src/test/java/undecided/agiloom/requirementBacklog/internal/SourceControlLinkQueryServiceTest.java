package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemSourceControlLink;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("SourceControlLinkQueryServiceのテスト")
class SourceControlLinkQueryServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(1003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1999L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(100L);
  private static final LocalDateTime FIRST_AT = LocalDateTime.of(2026, 12, 2, 9, 0);
  private static final LocalDateTime SECOND_AT = LocalDateTime.of(2026, 12, 2, 10, 0);

  private final BacklogItemRepository backlogItemRepository = mock(BacklogItemRepository.class);
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository =
      mock(ScrumTeamSubsetRepository.class);
  private final BacklogItemSourceControlLinkRepository linkRepository =
      mock(BacklogItemSourceControlLinkRepository.class);
  private final SourceControlLinkQueryService service =
      new SourceControlLinkQueryService(
          backlogItemRepository, scrumTeamSubsetRepository, linkRepository);

  private BacklogItem item() {
    return BacklogItem.builder()
        .id(ITEM_ID)
        .title("Item")
        .creatorName("Creator")
        .scrumTeamId(TEAM_ID)
        .status(BacklogItemStatus.ACCEPTED)
        .createdAt(LocalDateTime.now())
        .updatedAt(LocalDateTime.now())
        .build();
  }

  private ScrumTeamSubset team() {
    return ScrumTeamSubset.builder()
        .id(TEAM_ID)
        .name("Team")
        .poEmployeeId(PO_ID)
        .memberEmployeeIds(List.of(PO_ID, MEMBER_ID))
        .updatedAt(LocalDateTime.now())
        .build();
  }

  private BacklogItemSourceControlLink link(
      long id, SourceControlLinkType type, String identifier, LocalDateTime createdAt) {
    return BacklogItemSourceControlLink.builder()
        .id(SnowflakeId.of(id))
        .backlogItemId(ITEM_ID)
        .linkType(type)
        .identifier(identifier)
        .url("https://github.com/example/repo")
        .title("タイトル" + id)
        .linkedBy(MEMBER_ID)
        .createdAt(createdAt)
        .updatedAt(createdAt)
        .build();
  }

  private void givenItemAndTeam() {
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item()));
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team()));
  }

  @Test
  @DisplayName("チームメンバーが一覧を取得したとき、作成順にリンクが返る")
  void memberGetsLinksInCreatedOrder() {
    givenItemAndTeam();
    when(linkRepository.findByBacklogItemIdOrderByCreatedAtAsc(ITEM_ID))
        .thenReturn(
            List.of(
                link(900L, SourceControlLinkType.COMMIT, "abc1234", FIRST_AT),
                link(901L, SourceControlLinkType.PULL_REQUEST, "42", SECOND_AT)));

    BacklogItemSourceControlLinksResponse response = service.getLinks(ITEM_ID, MEMBER_ID);

    assertThat(response.getBacklogItemId()).isEqualTo(ITEM_ID);
    assertThat(response.getLinks()).hasSize(2);
    SourceControlLinkResponse first = response.getLinks().get(0);
    assertThat(first.getLinkId()).isEqualTo(SnowflakeId.of(900L));
    assertThat(first.getLinkType()).isEqualTo(SourceControlLinkType.COMMIT);
    assertThat(first.getLinkTypeLabel()).isEqualTo("コミット");
    assertThat(first.getIdentifier()).isEqualTo("abc1234");
    assertThat(first.getUrl()).isEqualTo("https://github.com/example/repo");
    assertThat(first.getTitle()).isEqualTo("タイトル900");
    assertThat(first.getLinkedBy()).isEqualTo(MEMBER_ID);
    assertThat(first.getCreatedAt()).isEqualTo(FIRST_AT);
    SourceControlLinkResponse second = response.getLinks().get(1);
    assertThat(second.getLinkType()).isEqualTo(SourceControlLinkType.PULL_REQUEST);
    assertThat(second.getLinkTypeLabel()).isEqualTo("プルリクエスト");
    assertThat(second.getIdentifier()).isEqualTo("42");
  }

  @Test
  @DisplayName("バックログ項目が存在しないとき、エラーになる")
  void itemNotFoundRejected() {
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getLinks(ITEM_ID, MEMBER_ID))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("チームメンバーでない従業員が取得したとき、権限エラーになる")
  void nonMemberRejected() {
    givenItemAndTeam();

    assertThatThrownBy(() -> service.getLinks(ITEM_ID, OUTSIDER_ID))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
  }
}
