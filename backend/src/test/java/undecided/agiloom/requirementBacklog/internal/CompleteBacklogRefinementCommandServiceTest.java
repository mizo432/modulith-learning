package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import undecided.agiloom.requirementBacklog.spi.BacklogRefinementCompleted;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("CompleteBacklogRefinementCommandServiceの単体テスト（UC-BL-018）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CompleteBacklogRefinementCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);
  private static final SnowflakeId ITEM_ID = SnowflakeId.of(1L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 1, 21, 0);
  private static final Clock FIXED_CLOCK =
      Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

  @Mock private BacklogItemRepository backlogItemRepository;
  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private CompleteBacklogRefinementCommandService service;
  private BacklogItem item;

  @BeforeEach
  void setUp() {
    service =
        new CompleteBacklogRefinementCommandService(
            backlogItemRepository, scrumTeamSubsetRepository, eventPublisher, FIXED_CLOCK);
    ScrumTeamSubset team =
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Test Team")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build();
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team));
    item = buildItem(null);
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item));
  }

  private BacklogItem buildItem(LocalDateTime refinedAt) {
    return BacklogItem.builder()
        .id(ITEM_ID)
        .title("項目1")
        .creatorName("作成者")
        .scrumTeamId(TEAM_ID)
        .refinedAt(refinedAt)
        .createdAt(LocalDateTime.now())
        .updatedAt(LocalDateTime.now())
        .build();
  }

  private CompleteBacklogRefinementCommand command(SnowflakeId actor) {
    return CompleteBacklogRefinementCommand.builder()
        .backlogItemId(ITEM_ID)
        .actorEmployeeId(actor)
        .build();
  }

  @Test
  @DisplayName("チームメンバーがリファインメントを完了したとき、完了日時が現在時刻で設定されEVT-BL-020が発行されること")
  void shouldCompleteRefinementAndPublishEvent() {
    BacklogItem result = service.execute(command(MEMBER_ID));

    assertThat(result.getRefinedAt()).isEqualTo(NOW);
    verify(backlogItemRepository).save(item);

    ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(eventCaptor.capture());
    assertThat(eventCaptor.getValue()).isInstanceOf(BacklogRefinementCompleted.class);
    BacklogRefinementCompleted event = (BacklogRefinementCompleted) eventCaptor.getValue();
    assertThat(event.backlogItemId()).isEqualTo(ITEM_ID);
    assertThat(event.actorEmployeeId()).isEqualTo(MEMBER_ID);
    assertThat(event.occurredAt()).isEqualTo(NOW);
  }

  @Test
  @DisplayName("チームメンバーでない利用者が完了したとき、拒否され完了日時は設定されないこと")
  void shouldDenyNonMember() {
    assertThatThrownBy(() -> service.execute(command(OUTSIDER_ID)))
        .isInstanceOf(BacklogItemPermissionDeniedException.class);
    assertThat(item.getRefinedAt()).isNull();
    verify(backlogItemRepository, never()).save(any());
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("存在しない項目を完了しようとしたとき、拒否されること")
  void shouldRejectWhenItemNotFound() {
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.execute(command(MEMBER_ID)))
        .isInstanceOf(IllegalArgumentException.class);
    verify(eventPublisher, never()).publishEvent(any());
  }

  @Test
  @DisplayName("既に完了済みの項目を再度完了したとき、完了日時が新しい時刻に更新されイベントが再度発行されること")
  void shouldUpdateRefinedAtOnSecondCompletion() {
    LocalDateTime previous = LocalDateTime.of(2026, 11, 30, 10, 0);
    BacklogItem refinedItem = buildItem(previous);
    when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(refinedItem));

    BacklogItem result = service.execute(command(MEMBER_ID));

    assertThat(result.getRefinedAt()).isEqualTo(NOW);
    verify(eventPublisher).publishEvent(any(BacklogRefinementCompleted.class));
  }
}
