package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.mockito.ArgumentCaptor;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelation;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelationType;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("RemoveBacklogItemRelationCommandServiceのテスト")
class RemoveBacklogItemRelationCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(1003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1999L);
  private static final SnowflakeId ITEM_A = SnowflakeId.of(100L);
  private static final SnowflakeId ITEM_B = SnowflakeId.of(101L);
  private static final SnowflakeId ITEM_C = SnowflakeId.of(102L);
  private static final SnowflakeId RELATION_ID = SnowflakeId.of(800L);

  private final BacklogItemRepository backlogItemRepository = mock(BacklogItemRepository.class);
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository =
      mock(ScrumTeamSubsetRepository.class);
  private final BacklogItemRelationRepository relationRepository =
      mock(BacklogItemRelationRepository.class);
  private final RemoveBacklogItemRelationCommandService service =
      new RemoveBacklogItemRelationCommandService(
          backlogItemRepository, scrumTeamSubsetRepository, relationRepository);

  private BacklogItem item(SnowflakeId id) {
    return BacklogItem.builder()
        .id(id)
        .title("Item " + id.value())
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

  private BacklogItemRelation relation() {
    return BacklogItemRelation.builder()
        .id(RELATION_ID)
        .sourceItemId(ITEM_A)
        .targetItemId(ITEM_B)
        .relationType(BacklogItemRelationType.SIMILAR)
        .createdBy(PO_ID)
        .createdAt(LocalDateTime.now())
        .build();
  }

  private void givenRelation() {
    when(relationRepository.findById(RELATION_ID)).thenReturn(Optional.of(relation()));
    when(backlogItemRepository.findById(ITEM_A)).thenReturn(Optional.of(item(ITEM_A)));
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team()));
  }

  private RemoveBacklogItemRelationCommand command(SnowflakeId itemId, SnowflakeId actor) {
    return RemoveBacklogItemRelationCommand.builder()
        .backlogItemId(itemId)
        .relationId(RELATION_ID)
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("チームメンバーが関連を削除したとき、その関連が削除される")
  void memberRemovesRelation() {
    givenRelation();

    service.execute(command(ITEM_A, MEMBER_ID));

    ArgumentCaptor<BacklogItemRelation> captor = ArgumentCaptor.forClass(BacklogItemRelation.class);
    verify(relationRepository).delete(captor.capture());
    assertThat(captor.getValue().getId()).isEqualTo(RELATION_ID);
  }

  @Test
  @DisplayName("パス項目と関係のない関連を削除しようとしたとき、エラーとなり削除されない")
  void unrelatedItemRejected() {
    givenRelation();

    assertThatThrownBy(() -> service.execute(command(ITEM_C, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(relationRepository, never()).delete(any());
  }

  @Test
  @DisplayName("関連が存在しないとき、エラーとなり削除されない")
  void relationNotFoundRejected() {
    when(relationRepository.findById(RELATION_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(ITEM_A, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(relationRepository, never()).delete(any());
  }

  @Test
  @DisplayName("チームメンバーでない従業員が関連を削除しようとしたとき、権限エラーとなり削除されない")
  void nonMemberRejected() {
    givenRelation();

    assertThatThrownBy(() -> service.execute(command(ITEM_A, OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
    verify(relationRepository, never()).delete(any());
  }
}
