package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelation;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelationSet;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelationType;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("AddBacklogItemRelationCommandServiceのテスト")
class AddBacklogItemRelationCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId OTHER_TEAM_ID = SnowflakeId.of(11L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(1003L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(1999L);
  private static final SnowflakeId ITEM_A = SnowflakeId.of(100L);
  private static final SnowflakeId ITEM_B = SnowflakeId.of(101L);
  private static final SnowflakeId NEW_ID = SnowflakeId.of(900L);
  private static final Clock FIXED_CLOCK =
      Clock.fixed(Instant.parse("2026-12-02T00:00:00Z"), ZoneOffset.UTC);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 0, 0);

  private final BacklogItemRepository backlogItemRepository = mock(BacklogItemRepository.class);
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository =
      mock(ScrumTeamSubsetRepository.class);
  private final BacklogItemRelationRepository relationRepository =
      mock(BacklogItemRelationRepository.class);
  private final SnowflakeIdGenerator snowflakeIdGenerator = mock(SnowflakeIdGenerator.class);
  private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
  private final AddBacklogItemRelationCommandService service =
      new AddBacklogItemRelationCommandService(
          backlogItemRepository,
          scrumTeamSubsetRepository,
          relationRepository,
          snowflakeIdGenerator,
          eventPublisher,
          FIXED_CLOCK);

  private BacklogItem item(SnowflakeId id, SnowflakeId teamId) {
    return BacklogItem.builder()
        .id(id)
        .title("Item " + id.value())
        .creatorName("Creator")
        .scrumTeamId(teamId)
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

  private void givenItems(SnowflakeId sourceTeamId, SnowflakeId targetTeamId) {
    when(backlogItemRepository.findById(ITEM_A))
        .thenReturn(Optional.of(item(ITEM_A, sourceTeamId)));
    when(backlogItemRepository.findById(ITEM_B))
        .thenReturn(Optional.of(item(ITEM_B, targetTeamId)));
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team()));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_ID);
  }

  private AddBacklogItemRelationCommand command(
      BacklogItemRelationType type, SnowflakeId actor) {
    return AddBacklogItemRelationCommand.builder()
        .sourceItemId(ITEM_A)
        .targetItemId(ITEM_B)
        .relationType(type)
        .description("関連の説明")
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("チームメンバーが関連を設定したとき、関連が保存され、設定イベントが発行される")
  void memberAddsRelation() {
    givenItems(TEAM_ID, TEAM_ID);
    when(relationRepository.findBySourceItemIdAndTargetItemIdAndRelationType(
            ITEM_A, ITEM_B, BacklogItemRelationType.SIMILAR))
        .thenReturn(Optional.empty());

    SnowflakeId id = service.execute(command(BacklogItemRelationType.SIMILAR, MEMBER_ID));

    assertThat(id).isEqualTo(NEW_ID);
    ArgumentCaptor<BacklogItemRelation> captor = ArgumentCaptor.forClass(BacklogItemRelation.class);
    verify(relationRepository).save(captor.capture());
    BacklogItemRelation saved = captor.getValue();
    assertThat(saved.getSourceItemId()).isEqualTo(ITEM_A);
    assertThat(saved.getTargetItemId()).isEqualTo(ITEM_B);
    assertThat(saved.getRelationType()).isEqualTo(BacklogItemRelationType.SIMILAR);
    assertThat(saved.getDescription()).isEqualTo("関連の説明");
    assertThat(saved.getCreatedBy()).isEqualTo(MEMBER_ID);
    assertThat(saved.getCreatedAt()).isEqualTo(NOW);
    ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(eventCaptor.capture());
    BacklogItemRelationSet event = (BacklogItemRelationSet) eventCaptor.getValue();
    assertThat(event.relationId()).isEqualTo(NEW_ID);
    assertThat(event.sourceItemId()).isEqualTo(ITEM_A);
    assertThat(event.targetItemId()).isEqualTo(ITEM_B);
    assertThat(event.relationType()).isEqualTo(BacklogItemRelationType.SIMILAR);
    assertThat(event.scrumTeamId()).isEqualTo(TEAM_ID);
    assertThat(event.actorEmployeeId()).isEqualTo(MEMBER_ID);
    assertThat(event.occurredAt()).isEqualTo(NOW);
  }

  @Test
  @DisplayName("類似／参照／依存の各種別で関連を設定したとき、それぞれ保存される")
  void addsEachRelationType() {
    givenItems(TEAM_ID, TEAM_ID);
    when(relationRepository.findBySourceItemIdAndTargetItemIdAndRelationType(any(), any(), any()))
        .thenReturn(Optional.empty());

    for (BacklogItemRelationType type : BacklogItemRelationType.values()) {
      service.execute(command(type, PO_ID));
    }

    ArgumentCaptor<BacklogItemRelation> captor = ArgumentCaptor.forClass(BacklogItemRelation.class);
    verify(relationRepository, times(3)).save(captor.capture());
    assertThat(captor.getAllValues())
        .extracting(BacklogItemRelation::getRelationType)
        .containsExactly(
            BacklogItemRelationType.SIMILAR,
            BacklogItemRelationType.REFERENCE,
            BacklogItemRelationType.DEPENDENCY);
  }

  @Test
  @DisplayName("対象の項目が存在しないとき、エラーとなり保存されない")
  void targetNotFoundRejected() {
    when(backlogItemRepository.findById(ITEM_A)).thenReturn(Optional.of(item(ITEM_A, TEAM_ID)));
    when(backlogItemRepository.findById(ITEM_B)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(BacklogItemRelationType.SIMILAR, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(relationRepository, never()).save(any());
  }

  @Test
  @DisplayName("関連元の項目が存在しないとき、エラーとなり保存されない")
  void sourceNotFoundRejected() {
    when(backlogItemRepository.findById(ITEM_A)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(BacklogItemRelationType.SIMILAR, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(relationRepository, never()).save(any());
  }

  @Test
  @DisplayName("自分自身を対象に関連を設定したとき、エラーとなり保存されない")
  void selfRelationRejected() {
    when(backlogItemRepository.findById(ITEM_A)).thenReturn(Optional.of(item(ITEM_A, TEAM_ID)));
    AddBacklogItemRelationCommand selfCommand =
        AddBacklogItemRelationCommand.builder()
            .sourceItemId(ITEM_A)
            .targetItemId(ITEM_A)
            .relationType(BacklogItemRelationType.REFERENCE)
            .actorEmployeeId(MEMBER_ID)
            .build();

    assertThatThrownBy(() -> service.execute(selfCommand))
        .isInstanceOf(IllegalArgumentException.class);
    verify(relationRepository, never()).save(any());
  }

  @Test
  @DisplayName("別のチームの項目を対象にしたとき、エラーとなり保存されない")
  void differentTeamRejected() {
    givenItems(TEAM_ID, OTHER_TEAM_ID);

    assertThatThrownBy(() -> service.execute(command(BacklogItemRelationType.SIMILAR, MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(relationRepository, never()).save(any());
  }

  @Test
  @DisplayName("チームメンバーでない従業員が関連を設定したとき、権限エラーとなり保存されない")
  void nonMemberRejected() {
    givenItems(TEAM_ID, TEAM_ID);

    assertThatThrownBy(() -> service.execute(command(BacklogItemRelationType.SIMILAR, OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
    verify(relationRepository, never()).save(any());
  }

  @Test
  @DisplayName("同じ対象に同じ種別の関連が既にあるとき、重複エラーとなり保存されない")
  void duplicateRejected() {
    givenItems(TEAM_ID, TEAM_ID);
    when(relationRepository.findBySourceItemIdAndTargetItemIdAndRelationType(
            ITEM_A, ITEM_B, BacklogItemRelationType.SIMILAR))
        .thenReturn(
            Optional.of(
                BacklogItemRelation.builder()
                    .id(SnowflakeId.of(800L))
                    .sourceItemId(ITEM_A)
                    .targetItemId(ITEM_B)
                    .relationType(BacklogItemRelationType.SIMILAR)
                    .createdBy(PO_ID)
                    .createdAt(LocalDateTime.now())
                    .build()));

    assertThatThrownBy(() -> service.execute(command(BacklogItemRelationType.SIMILAR, MEMBER_ID)))
        .isInstanceOf(IllegalStateException.class);
    verify(relationRepository, never()).save(any());
  }
}
