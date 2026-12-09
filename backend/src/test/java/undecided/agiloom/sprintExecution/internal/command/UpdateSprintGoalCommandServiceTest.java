package undecided.agiloom.sprintExecution.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.sprintExecution.internal.SprintGoalRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintGoal;
import undecided.agiloom.sprintExecution.spi.SprintGoalUpdated;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("Sprint Goal更新コマンドサービスの単体テスト（UC-SP-005）")
class UpdateSprintGoalCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId GOAL_ID = SnowflakeId.of(5001L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 9, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintRepository sprintRepository;
  @Mock private SprintGoalRepository sprintGoalRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateSprintGoalCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new UpdateSprintGoalCommandService(
            sprintRepository, sprintGoalRepository, eventPublisher, FIXED_CLOCK);
  }

  private Sprint sprint(LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(SnowflakeId.of(3000L))
        .sprintNumber(1)
        .title("Sprint 1")
        .status(SprintStatus.PLANNED)
        .teamId(SnowflakeId.of(2000L))
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .deletedAt(deletedAt)
        .build();
  }

  private SprintGoal existingGoal(LocalDateTime deletedAt) {
    return SprintGoal.builder()
        .id(GOAL_ID)
        .sprintId(SPRINT_ID)
        .goalDescription("旧い目的")
        .relatedItems("PBI-0")
        .version(0L)
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .deletedAt(deletedAt)
        .build();
  }

  private UpdateSprintGoalCommand command(String goalDescription, String relatedItems) {
    return UpdateSprintGoalCommand.builder()
        .sprintId(SPRINT_ID)
        .goalDescription(goalDescription)
        .relatedItems(relatedItems)
        .build();
  }

  private void givenUpdatableGoal() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintGoalRepository.findBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(existingGoal(null)));
    when(sprintGoalRepository.save(any(SprintGoal.class))).thenAnswer(i -> i.getArgument(0));
  }

  private SprintGoal capturedSaved() {
    ArgumentCaptor<SprintGoal> captor = ArgumentCaptor.forClass(SprintGoal.class);
    verify(sprintGoalRepository).save(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("Sprint Goalを更新したとき、目的と関連項目を置き換えて保存し、IDを返す")
  void shouldUpdateSprintGoal() {
    givenUpdatableGoal();

    SnowflakeId id = service.execute(command("ログイン機能を完成させる", "PBI-1, PBI-2"));

    assertThat(id).isEqualTo(GOAL_ID);
    SprintGoal saved = capturedSaved();
    assertThat(saved.getId()).isEqualTo(GOAL_ID);
    assertThat(saved.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(saved.getGoalDescription()).isEqualTo("ログイン機能を完成させる");
    assertThat(saved.getRelatedItems()).isEqualTo("PBI-1, PBI-2");
  }

  @Test
  @DisplayName("Sprint Goalを更新したとき、作成日時は変えず更新日時をClockの現在日時にする")
  void shouldKeepCreatedAtAndRefreshUpdatedAt() {
    givenUpdatableGoal();

    service.execute(command("新しい目的", null));

    SprintGoal saved = capturedSaved();
    assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("関連項目を指定しないとき、関連項目は消去される（全項目更新）")
  void shouldClearRelatedItemsWhenOmitted() {
    givenUpdatableGoal();

    service.execute(command("新しい目的", null));

    assertThat(capturedSaved().getRelatedItems()).isNull();
  }

  @Test
  @DisplayName("Sprint Goalを更新したとき、SprintGoalUpdatedイベント（EVT-SP-004）が発行される")
  void shouldPublishSprintGoalUpdated() {
    givenUpdatableGoal();

    service.execute(command("新しい目的", "PBI-9"));

    ArgumentCaptor<SprintGoalUpdated> captor = ArgumentCaptor.forClass(SprintGoalUpdated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    SprintGoalUpdated event = captor.getValue();
    assertThat(event.sprintGoalId()).isEqualTo(GOAL_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.goalDescription()).isEqualTo("新しい目的");
    assertThat(event.relatedItems()).isEqualTo("PBI-9");
    assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("目的がちょうど最大文字数のとき、更新できる")
  void shouldAcceptGoalDescriptionAtMaxLength() {
    givenUpdatableGoal();
    String atMax = "あ".repeat(SprintGoal.GOAL_DESCRIPTION_MAX_LENGTH);

    service.execute(command(atMax, null));

    assertThat(capturedSaved().getGoalDescription()).isEqualTo(atMax);
  }

  @Test
  @DisplayName("関連項目がちょうど最大文字数のとき、更新できる")
  void shouldAcceptRelatedItemsAtMaxLength() {
    givenUpdatableGoal();
    String atMax = "a".repeat(SprintGoal.RELATED_ITEMS_MAX_LENGTH);

    service.execute(command("目的", atMax));

    assertThat(capturedSaved().getRelatedItems()).isEqualTo(atMax);
  }

  @Test
  @DisplayName("目的が最大文字数を超えるとき、IllegalArgumentExceptionとなり更新しない")
  void shouldRejectTooLongGoalDescription() {
    assertThatThrownBy(
            () ->
                service.execute(
                    command("あ".repeat(SprintGoal.GOAL_DESCRIPTION_MAX_LENGTH + 1), null)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("goalDescription");
    verifyNoInteractions(sprintGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("目的が未入力のとき、IllegalArgumentExceptionとなり更新しない（UC-SP-005 代替フロー4a）")
  void shouldRejectNullGoalDescription() {
    assertThatThrownBy(() -> service.execute(command(null, null)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("goalDescription");
    verifyNoInteractions(sprintGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("目的が空白のみのとき、IllegalArgumentExceptionとなり更新しない")
  void shouldRejectBlankGoalDescription() {
    assertThatThrownBy(() -> service.execute(command("   ", null)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("goalDescription");
    verifyNoInteractions(sprintGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("関連項目が空白のみのとき、IllegalArgumentExceptionとなり更新しない")
  void shouldRejectBlankRelatedItems() {
    assertThatThrownBy(() -> service.execute(command("目的", " ")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("relatedItems");
    verifyNoInteractions(sprintGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("関連項目が最大文字数を超えるとき、IllegalArgumentExceptionとなり更新しない")
  void shouldRejectTooLongRelatedItems() {
    assertThatThrownBy(
            () ->
                service.execute(
                    command("目的", "a".repeat(SprintGoal.RELATED_ITEMS_MAX_LENGTH + 1))))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("relatedItems");
    verifyNoInteractions(sprintGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("スプリントIDが未指定のとき、IllegalArgumentExceptionとなる")
  void shouldRejectNullSprintId() {
    UpdateSprintGoalCommand command =
        UpdateSprintGoalCommand.builder().goalDescription("目的").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("sprintId");
    verifyNoInteractions(sprintRepository, sprintGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("スプリントが存在しないとき、EntityNotFoundExceptionとなり更新しない")
  void shouldThrowNotFoundWhenSprintMissing() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command("目的", null)))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint not found")
        .hasMessageContaining("1001");
    verify(sprintGoalRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、EntityNotFoundExceptionとなり更新しない")
  void shouldThrowNotFoundWhenSprintDeleted() {
    when(sprintRepository.findById(SPRINT_ID))
        .thenReturn(Optional.of(sprint(FIXED_TIME.minusDays(1))));

    assertThatThrownBy(() -> service.execute(command("目的", null)))
        .isInstanceOf(EntityNotFoundException.class);
    verify(sprintGoalRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("Sprint Goalが未設定のとき、EntityNotFoundExceptionとなり更新しない（UC-SP-005 前置条件）")
  void shouldThrowNotFoundWhenGoalNotSet() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintGoalRepository.findBySprintId(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command("目的", null)))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("Sprint Goal not found")
        .hasMessageContaining("1001");
    verify(sprintGoalRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("Sprint Goalが論理削除済みのとき、EntityNotFoundExceptionとなり更新しない")
  void shouldThrowNotFoundWhenGoalDeleted() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintGoalRepository.findBySprintId(SPRINT_ID))
        .thenReturn(Optional.of(existingGoal(FIXED_TIME.minusDays(1))));

    assertThatThrownBy(() -> service.execute(command("目的", null)))
        .isInstanceOf(EntityNotFoundException.class);
    verify(sprintGoalRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }
}
