package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
@DisplayName("UnlinkSourceControlInfoCommandServiceのテスト")
class UnlinkSourceControlInfoCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(1003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1999L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(100L);
  private static final SnowflakeId OTHER_ITEM_ID = SnowflakeId.of(101L);
  private static final SnowflakeId LINK_ID = SnowflakeId.of(900L);

  private final BacklogItemRepository backlogItemRepository = mock(BacklogItemRepository.class);
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository =
      mock(ScrumTeamSubsetRepository.class);
  private final BacklogItemSourceControlLinkRepository linkRepository =
      mock(BacklogItemSourceControlLinkRepository.class);
  private final UnlinkSourceControlInfoCommandService service =
      new UnlinkSourceControlInfoCommandService(
          backlogItemRepository, scrumTeamSubsetRepository, linkRepository);

  private BacklogItem item(SnowflakeId id) {
    return BacklogItem.builder()
        .id(id)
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

  private BacklogItemSourceControlLink link(SnowflakeId backlogItemId) {
    return BacklogItemSourceControlLink.builder()
        .id(LINK_ID)
        .backlogItemId(backlogItemId)
        .linkType(SourceControlLinkType.COMMIT)
        .identifier("abc1234")
        .linkedBy(MEMBER_ID)
        .createdAt(LocalDateTime.now())
        .updatedAt(LocalDateTime.now())
        .build();
  }

  private UnlinkSourceControlInfoCommand command(SnowflakeId actor) {
    return UnlinkSourceControlInfoCommand.builder()
        .backlogItemId(ITEM_ID)
        .linkId(LINK_ID)
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("チームメンバーが関連付けを解除したとき、リンクが削除される")
  void memberUnlinks() {
    BacklogItemSourceControlLink link = link(ITEM_ID);
    when(linkRepository.findById(LINK_ID)).thenReturn(Optional.of(link));
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item(ITEM_ID)));
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team()));

    assertThatCode(() -> service.execute(command(MEMBER_ID))).doesNotThrowAnyException();

    verify(linkRepository).delete(link);
  }

  @Test
  @DisplayName("存在しないリンクを解除したとき、エラーとなり削除されない")
  void linkNotFoundRejected() {
    when(linkRepository.findById(LINK_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(linkRepository, never()).delete(any());
  }

  @Test
  @DisplayName("他の項目のリンクを解除しようとしたとき、エラーとなり削除されない")
  void otherItemsLinkRejected() {
    when(linkRepository.findById(LINK_ID)).thenReturn(Optional.of(link(OTHER_ITEM_ID)));

    assertThatThrownBy(() -> service.execute(command(MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(linkRepository, never()).delete(any());
  }

  @Test
  @DisplayName("チームメンバーでない従業員が解除したとき、権限エラーとなり削除されない")
  void nonMemberRejected() {
    when(linkRepository.findById(LINK_ID)).thenReturn(Optional.of(link(ITEM_ID)));
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item(ITEM_ID)));
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team()));

    assertThatThrownBy(() -> service.execute(command(OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
    verify(linkRepository, never()).delete(any());
  }
}
