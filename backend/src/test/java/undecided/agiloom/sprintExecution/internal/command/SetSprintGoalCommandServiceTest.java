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
import undecided.agiloom.sprintExecution.spi.SprintGoalSet;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("Sprint Goal設定コマンドサービスの単体テスト（UC-SP-004）")
class SetSprintGoalCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId GOAL_ID = SnowflakeId.of(5001L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 9, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintRepository sprintRepository;
  @Mock private SprintGoalRepository sprintGoalRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private SetSprintGoalCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new SetSprintGoalCommandService(
            sprintRepository, sprintGoalRepository, snowflakeIdGenerator, eventPublisher, FIXED_CLOCK);
  }

  private Sprint sprint(LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(SnowflakeId.of(3000L))
        .sprintNumber(1)
        .title("Sprint 1")
        .status(SprintStatus.PLANNED)
        .teamId(SnowflakeId.of(2000L))
        .createdAt(FIXED_TIME)
        .updatedAt(FIXED_TIME)
        .deletedAt(deletedAt)
        .build();
  }

  private SetSprintGoalCommand command(String goalDescription, String relatedItems) {
    return SetSprintGoalCommand.builder()
        .sprintId(SPRINT_ID)
        .goalDescription(goalDescription)
        .relatedItems(relatedItems)
        .build();
  }

  private void givenSettableSprint() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintGoalRepository.existsBySprintId(SPRINT_ID)).thenReturn(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(GOAL_ID);
    when(sprintGoalRepository.save(any(SprintGoal.class))).thenAnswer(i -> i.getArgument(0));
  }

  @Test
  @DisplayName("Sprint Goalを設定したとき、Snowflake IDで採番して保存し、IDを返す")
  void shouldSaveSprintGoal() {
    givenSettableSprint();

    SnowflakeId id = service.execute(command("ログイン機能を完成させる", "PBI-1, PBI-2"));

    assertThat(id).isEqualTo(GOAL_ID);
    ArgumentCaptor<SprintGoal> captor = ArgumentCaptor.forClass(SprintGoal.class);
    verify(sprintGoalRepository).save(captor.capture());
    SprintGoal saved = captor.getValue();
    assertThat(saved.getId()).isEqualTo(GOAL_ID);
    assertThat(saved.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(saved.getGoalDescription()).isEqualTo("ログイン機能を完成させる");
    assertThat(saved.getRelatedItems()).isEqualTo("PBI-1, PBI-2");
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getDeletedAt()).isNull();
  }

  @Test
  @DisplayName("Sprint Goalを設定したとき、SprintGoalSetイベント（EVT-SP-003）が発行される")
  void shouldPublishSprintGoalSet() {
    givenSettableSprint();

    service.execute(command("ログイン機能を完成させる", "PBI-1"));

    ArgumentCaptor<SprintGoalSet> captor = ArgumentCaptor.forClass(SprintGoalSet.class);
    verify(eventPublisher).publishEvent(captor.capture());
    SprintGoalSet event = captor.getValue();
    assertThat(event.sprintGoalId()).isEqualTo(GOAL_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.goalDescription()).isEqualTo("ログイン機能を完成させる");
    assertThat(event.relatedItems()).isEqualTo("PBI-1");
    assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("関連項目が未指定のとき、関連項目なしで保存する")
  void shouldSaveWithoutRelatedItems() {
    givenSettableSprint();

    service.execute(command("ログイン機能を完成させる", null));

    ArgumentCaptor<SprintGoal> captor = ArgumentCaptor.forClass(SprintGoal.class);
    verify(sprintGoalRepository).save(captor.capture());
    assertThat(captor.getValue().getRelatedItems()).isNull();
  }

  @Test
  @DisplayName("目的がちょうど最大文字数のとき、保存できる")
  void shouldAcceptGoalDescriptionAtMaxLength() {
    givenSettableSprint();

    service.execute(command("あ".repeat(SprintGoal.GOAL_DESCRIPTION_MAX_LENGTH), null));

    verify(sprintGoalRepository).save(any(SprintGoal.class));
  }

  @Test
  @DisplayName("目的の最大文字数は500文字（UC-SP-004 制約2）")
  void goalDescriptionMaxLengthIs500() {
    assertThat(SprintGoal.GOAL_DESCRIPTION_MAX_LENGTH).isEqualTo(500);
  }

  @Test
  @DisplayName("目的が最大文字数を超えるとき、IllegalArgumentExceptionとなり保存しない")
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
  @DisplayName("目的が未入力のとき、IllegalArgumentExceptionとなり保存しない")
  void shouldRejectNullGoalDescription() {
    assertThatThrownBy(() -> service.execute(command(null, null)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("goalDescription");
    verifyNoInteractions(sprintGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("目的が空白のみのとき、IllegalArgumentExceptionとなり保存しない")
  void shouldRejectBlankGoalDescription() {
    assertThatThrownBy(() -> service.execute(command("   ", null)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("goalDescription");
    verifyNoInteractions(sprintGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("関連項目が空白のみのとき、IllegalArgumentExceptionとなり保存しない")
  void shouldRejectBlankRelatedItems() {
    assertThatThrownBy(() -> service.execute(command("目的", " ")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("relatedItems");
    verifyNoInteractions(sprintGoalRepository, eventPublisher);
  }

  @Test
  @DisplayName("関連項目が最大文字数を超えるとき、IllegalArgumentExceptionとなり保存しない")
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
    SetSprintGoalCommand command =
        SetSprintGoalCommand.builder().goalDescription("目的").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("sprintId");
  }

  @Test
  @DisplayName("スプリントが存在しないとき、EntityNotFoundExceptionとなり保存しない")
  void shouldThrowNotFoundWhenSprintMissing() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command("目的", null)))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("1001");
    verify(sprintGoalRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("スプリントが論理削除済みのとき、EntityNotFoundExceptionとなり保存しない")
  void shouldThrowNotFoundWhenSprintDeleted() {
    when(sprintRepository.findById(SPRINT_ID))
        .thenReturn(Optional.of(sprint(FIXED_TIME.minusDays(1))));

    assertThatThrownBy(() -> service.execute(command("目的", null)))
        .isInstanceOf(EntityNotFoundException.class);
    verify(sprintGoalRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("Sprint Goalが設定済みのとき、IllegalStateExceptionとなり保存しない")
  void shouldRejectWhenAlreadySet() {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintGoalRepository.existsBySprintId(SPRINT_ID)).thenReturn(true);

    assertThatThrownBy(() -> service.execute(command("目的", null)))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("already");
    verify(sprintGoalRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }
}
