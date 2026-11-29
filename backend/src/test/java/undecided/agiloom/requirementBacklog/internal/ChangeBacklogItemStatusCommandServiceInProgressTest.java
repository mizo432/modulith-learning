package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatusChanged;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("ChangeBacklogItemStatusCommandServiceのIN_PROGRESS遷移テスト")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ChangeBacklogItemStatusCommandServiceInProgressTest {

  private static final SnowflakeId ITEM_ID = SnowflakeId.of(100L);
  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId PO_ID = SnowflakeId.of(100L);
  private static final SnowflakeId SM_ID = SnowflakeId.of(200L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(500L);

  @Mock private BacklogItemRepository backlogItemRepository;
  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private ChangeBacklogItemStatusCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new ChangeBacklogItemStatusCommandService(
            backlogItemRepository, scrumTeamSubsetRepository, eventPublisher,
            Clock.systemDefaultZone());
  }

  private BacklogItem estimatedItem(boolean withSprint) {
    BacklogItem item =
        BacklogItem.builder()
            .id(ITEM_ID)
            .title("Test Item")
            .creatorName("Creator")
            .scrumTeamId(TEAM_ID)
            .value(50)
            .storyPoint(13)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    item.changeStatus(BacklogItemStatus.ACCEPTED, LocalDateTime.now());
    item.changeStatus(BacklogItemStatus.READY, LocalDateTime.now());
    item.changeStatus(BacklogItemStatus.ESTIMATED, LocalDateTime.now());
    if (withSprint) {
      item.assignToSprint(SPRINT_ID, LocalDateTime.now());
    }
    return item;
  }

  private BacklogItem inProgressItem() {
    BacklogItem item = estimatedItem(true);
    item.changeStatus(BacklogItemStatus.IN_PROGRESS, LocalDateTime.now());
    return item;
  }

  private ScrumTeamSubset teamWithMembers() {
    return ScrumTeamSubset.builder()
        .id(TEAM_ID)
        .name("Test Team")
        .poEmployeeId(PO_ID)
        .poName("PO Name")
        .smEmployeeId(SM_ID)
        .smName("SM Name")
        .memberEmployeeIds(List.of(PO_ID, SM_ID, MEMBER_ID))
        .updatedAt(LocalDateTime.now())
        .build();
  }

  private ChangeBacklogItemStatusCommand command(BacklogItemStatus target, SnowflakeId actorId) {
    return ChangeBacklogItemStatusCommand.builder()
        .backlogItemId(ITEM_ID)
        .targetStatus(target)
        .actorEmployeeId(actorId)
        .build();
  }

  private void stubRepositories(BacklogItem item) {
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item));
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(teamWithMembers()));
  }

  @Nested
  @DisplayName("ESTIMATED→IN_PROGRESS遷移")
  class EstimatedToInProgressTest {

    @Test
    @DisplayName("スプリント割当済みのESTIMATEDをチームメンバーがIN_PROGRESSに変更したとき、状態がIN_PROGRESSになりイベントが発行されること")
    void shouldMemberStartEstimatedItem() {
      BacklogItem item = estimatedItem(true);
      stubRepositories(item);

      service.execute(command(BacklogItemStatus.IN_PROGRESS, MEMBER_ID));

      assertThat(item.getStatus()).isEqualTo(BacklogItemStatus.IN_PROGRESS);
      verify(backlogItemRepository).save(item);
      ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
      verify(eventPublisher).publishEvent(captor.capture());
      assertThat(captor.getValue()).isInstanceOf(BacklogItemStatusChanged.class);
      BacklogItemStatusChanged event = (BacklogItemStatusChanged) captor.getValue();
      assertThat(event.fromStatus()).isEqualTo(BacklogItemStatus.ESTIMATED);
      assertThat(event.toStatus()).isEqualTo(BacklogItemStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("スプリント未割当のESTIMATEDをIN_PROGRESSに変更しようとしたとき、前提条件エラーになり状態が変わらないこと")
    void shouldRejectStartWithoutSprintAssignment() {
      BacklogItem item = estimatedItem(false);
      stubRepositories(item);

      assertThatThrownBy(() -> service.execute(command(BacklogItemStatus.IN_PROGRESS, MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("sprint");
      assertThat(item.getStatus()).isEqualTo(BacklogItemStatus.ESTIMATED);
      verify(backlogItemRepository, never()).save(any());
    }

    @Test
    @DisplayName("チーム外の従業員がESTIMATEDをIN_PROGRESSに変更しようとしたとき、権限エラーになり状態が変わらないこと")
    void shouldDenyOutsiderStart() {
      BacklogItem item = estimatedItem(true);
      stubRepositories(item);

      assertThatThrownBy(() -> service.execute(command(BacklogItemStatus.IN_PROGRESS, OUTSIDER_ID)))
          .isInstanceOf(BacklogItemPermissionDeniedException.class);
      assertThat(item.getStatus()).isEqualTo(BacklogItemStatus.ESTIMATED);
      verify(backlogItemRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }
  }

  @Nested
  @DisplayName("IN_PROGRESS→DONE遷移")
  class InProgressToDoneTest {

    @Test
    @DisplayName("IN_PROGRESSをチームメンバーがDONEに変更したとき、状態がDONEになりイベントが発行されること")
    void shouldMemberCompleteInProgressItem() {
      BacklogItem item = inProgressItem();
      stubRepositories(item);

      service.execute(command(BacklogItemStatus.DONE, MEMBER_ID));

      assertThat(item.getStatus()).isEqualTo(BacklogItemStatus.DONE);
      verify(backlogItemRepository).save(item);
      ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
      verify(eventPublisher).publishEvent(captor.capture());
      assertThat(captor.getValue()).isInstanceOf(BacklogItemStatusChanged.class);
      BacklogItemStatusChanged event = (BacklogItemStatusChanged) captor.getValue();
      assertThat(event.fromStatus()).isEqualTo(BacklogItemStatus.IN_PROGRESS);
      assertThat(event.toStatus()).isEqualTo(BacklogItemStatus.DONE);
    }

    @Test
    @DisplayName("チーム外の従業員がIN_PROGRESSをDONEに変更しようとしたとき、権限エラーになり状態が変わらないこと")
    void shouldDenyOutsiderComplete() {
      BacklogItem item = inProgressItem();
      stubRepositories(item);

      assertThatThrownBy(() -> service.execute(command(BacklogItemStatus.DONE, OUTSIDER_ID)))
          .isInstanceOf(BacklogItemPermissionDeniedException.class);
      assertThat(item.getStatus()).isEqualTo(BacklogItemStatus.IN_PROGRESS);
      verify(backlogItemRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("IN_PROGRESSからREADYへの変更は許可されていない遷移としてエラーになること")
    void shouldRejectInProgressToReady() {
      BacklogItem item = inProgressItem();
      stubRepositories(item);

      assertThatThrownBy(() -> service.execute(command(BacklogItemStatus.READY, PO_ID)))
          .isInstanceOf(IllegalStateException.class);
      assertThat(item.getStatus()).isEqualTo(BacklogItemStatus.IN_PROGRESS);
      verify(backlogItemRepository, never()).save(any());
    }

    @Test
    @DisplayName("DONEから他の状態への変更は許可されていない遷移としてエラーになること")
    void shouldRejectAnyTransitionFromDone() {
      BacklogItem item = inProgressItem();
      item.changeStatus(BacklogItemStatus.DONE, LocalDateTime.now());
      stubRepositories(item);

      assertThatThrownBy(() -> service.execute(command(BacklogItemStatus.READY, PO_ID)))
          .isInstanceOf(IllegalStateException.class);
      assertThat(item.getStatus()).isEqualTo(BacklogItemStatus.DONE);
      verify(backlogItemRepository, never()).save(any());
    }
  }
}
