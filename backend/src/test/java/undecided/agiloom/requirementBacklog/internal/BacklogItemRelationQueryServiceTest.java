package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelation;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelationType;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("BacklogItemRelationQueryServiceのテスト")
class BacklogItemRelationQueryServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ITEM_A = SnowflakeId.of(100L);
  private static final SnowflakeId ITEM_B = SnowflakeId.of(101L);
  private static final SnowflakeId ITEM_C = SnowflakeId.of(102L);

  private final BacklogItemRepository backlogItemRepository = mock(BacklogItemRepository.class);
  private final BacklogItemRelationRepository relationRepository =
      mock(BacklogItemRelationRepository.class);
  private final BacklogItemRelationQueryService service =
      new BacklogItemRelationQueryService(backlogItemRepository, relationRepository);

  private BacklogItem item(SnowflakeId id, String title) {
    return BacklogItem.builder()
        .id(id)
        .title(title)
        .creatorName("Creator")
        .scrumTeamId(TEAM_ID)
        .status(BacklogItemStatus.ACCEPTED)
        .createdAt(LocalDateTime.now())
        .updatedAt(LocalDateTime.now())
        .build();
  }

  private BacklogItemRelation relation(
      long id,
      SnowflakeId source,
      SnowflakeId target,
      BacklogItemRelationType type,
      String description,
      LocalDateTime createdAt) {
    return BacklogItemRelation.builder()
        .id(SnowflakeId.of(id))
        .sourceItemId(source)
        .targetItemId(target)
        .relationType(type)
        .description(description)
        .createdBy(PO_ID)
        .createdAt(createdAt)
        .build();
  }

  @Test
  @DisplayName("関連を取得したとき、起点の関連と対象としての関連の両方が相手のタイトル付きで作成順に返る")
  void returnsOutgoingAndIncomingWithTitles() {
    BacklogItemRelation outgoing =
        relation(
            800L,
            ITEM_A,
            ITEM_B,
            BacklogItemRelationType.SIMILAR,
            "似ている",
            LocalDateTime.of(2026, 12, 2, 10, 0));
    BacklogItemRelation incoming =
        relation(
            801L,
            ITEM_C,
            ITEM_A,
            BacklogItemRelationType.REFERENCE,
            null,
            LocalDateTime.of(2026, 12, 2, 9, 0));
    when(relationRepository.findBySourceItemId(ITEM_A)).thenReturn(List.of(outgoing));
    when(relationRepository.findByTargetItemId(ITEM_A)).thenReturn(List.of(incoming));
    when(backlogItemRepository.findById(ITEM_B)).thenReturn(Optional.of(item(ITEM_B, "項目B")));
    when(backlogItemRepository.findById(ITEM_C)).thenReturn(Optional.of(item(ITEM_C, "項目C")));

    BacklogItemRelationsResponse response = service.getRelations(ITEM_A);

    assertThat(response.getBacklogItemId()).isEqualTo(ITEM_A);
    assertThat(response.getRelations()).hasSize(2);
    BacklogItemRelationResponse first = response.getRelations().get(0);
    assertThat(first.getRelationId()).isEqualTo(SnowflakeId.of(801L));
    assertThat(first.getRelatedItemId()).isEqualTo(ITEM_C);
    assertThat(first.getRelatedItemTitle()).isEqualTo("項目C");
    assertThat(first.getRelationType()).isEqualTo(BacklogItemRelationType.REFERENCE);
    assertThat(first.getRelationTypeLabel()).isEqualTo("参照");
    assertThat(first.isOutgoing()).isFalse();
    BacklogItemRelationResponse second = response.getRelations().get(1);
    assertThat(second.getRelationId()).isEqualTo(SnowflakeId.of(800L));
    assertThat(second.getRelatedItemId()).isEqualTo(ITEM_B);
    assertThat(second.getRelatedItemTitle()).isEqualTo("項目B");
    assertThat(second.getRelationType()).isEqualTo(BacklogItemRelationType.SIMILAR);
    assertThat(second.getRelationTypeLabel()).isEqualTo("類似");
    assertThat(second.getDescription()).isEqualTo("似ている");
    assertThat(second.isOutgoing()).isTrue();
  }

  @Test
  @DisplayName("関連が無い項目の関連を取得したとき、空の一覧が返る")
  void returnsEmptyWhenNoRelations() {
    when(relationRepository.findBySourceItemId(ITEM_A)).thenReturn(List.of());
    when(relationRepository.findByTargetItemId(ITEM_A)).thenReturn(List.of());

    BacklogItemRelationsResponse response = service.getRelations(ITEM_A);

    assertThat(response.getBacklogItemId()).isEqualTo(ITEM_A);
    assertThat(response.getRelations()).isEmpty();
  }
}
