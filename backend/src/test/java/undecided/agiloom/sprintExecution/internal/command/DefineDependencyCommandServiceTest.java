package undecided.agiloom.sprintExecution.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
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
import undecided.agiloom.sprintExecution.internal.ActivityRepository;
import undecided.agiloom.sprintExecution.internal.DependencyRepository;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.agiloom.sprintExecution.spi.DependencyDefined;
import undecided.agiloom.sprintExecution.spi.DependencyType;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintStatus;
import undecided.agiloom.sprintExecution.spi.TaskStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("依存関係定義コマンドサービスの単体テスト（UC-SP-012）")
class DefineDependencyCommandServiceTest {

  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId OTHER_SPRINT_ID = SnowflakeId.of(1002L);
  private static final SnowflakeId SOURCE_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId TARGET_ID = SnowflakeId.of(5002L);
  private static final SnowflakeId THIRD_ID = SnowflakeId.of(5003L);
  private static final SnowflakeId DEPENDENCY_ID = SnowflakeId.of(7001L);
  private static final SnowflakeId ACTIVITY_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime DELETED_AT = LocalDateTime.of(2026, 12, 5, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 10, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SprintRepository sprintRepository;
  @Mock private SprintBacklogItemRepository sprintBacklogItemRepository;
  @Mock private DependencyRepository dependencyRepository;
  @Mock private ActivityRepository activityRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private DefineDependencyCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new DefineDependencyCommandService(
            sprintRepository,
            sprintBacklogItemRepository,
            dependencyRepository,
            activityRepository,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private Sprint sprint(@Nullable LocalDateTime deletedAt) {
    return Sprint.builder()
        .id(SPRINT_ID)
        .productId(SnowflakeId.of(3000L))
        .sprintNumber(1)
        .title("Sprint 1")
        .status(SprintStatus.ACTIVE)
        .teamId(SnowflakeId.of(2000L))
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .deletedAt(deletedAt)
        .build();
  }

  private SprintBacklogItem item(
      SnowflakeId id, SnowflakeId sprintId, @Nullable LocalDateTime deletedAt) {
    return SprintBacklogItem.create(
        id,
        sprintId,
        SnowflakeId.of(id.value() + 10_000L),
        "作業",
        TaskStatus.TODO,
        null,
        CREATED_AT,
        CREATED_AT,
        deletedAt);
  }

  private Dependency existing(SnowflakeId source, SnowflakeId target, DependencyType type) {
    return Dependency.create(
        SnowflakeId.of(source.value() * 10 + target.value()),
        source,
        target,
        type,
        null,
        CREATED_AT,
        CREATED_AT,
        null);
  }

  private DefineDependencyCommand.DefineDependencyCommandBuilder validCommand() {
    return DefineDependencyCommand.builder()
        .sprintId(SPRINT_ID)
        .sourceItemId(SOURCE_ID)
        .targetItemId(TARGET_ID)
        .dependencyType(DependencyType.BLOCKS)
        .description("APIが無いと画面を作れない")
        .actorEmployeeId(ACTOR_ID);
  }

  private void givenDefinable(List<Dependency> existingDependencies) {
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(null)));
    when(sprintBacklogItemRepository.findById(SOURCE_ID))
        .thenReturn(Optional.of(item(SOURCE_ID, SPRINT_ID, null)));
    when(sprintBacklogItemRepository.findById(TARGET_ID))
        .thenReturn(Optional.of(item(TARGET_ID, SPRINT_ID, null)));
    when(sprintBacklogItemRepository.findBySprintId(SPRINT_ID))
        .thenReturn(
            List.of(
                item(SOURCE_ID, SPRINT_ID, null),
                item(TARGET_ID, SPRINT_ID, null),
                item(THIRD_ID, SPRINT_ID, null)));
    when(dependencyRepository.existsBySourceItemIdAndTargetItemIdAndDeletedAtIsNull(
            SOURCE_ID, TARGET_ID))
        .thenReturn(false);
    when(dependencyRepository.findBySourceItemIdInAndDeletedAtIsNull(anyCollection()))
        .thenReturn(existingDependencies);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(DEPENDENCY_ID, ACTIVITY_ID);
    when(dependencyRepository.save(any(Dependency.class))).thenAnswer(i -> i.getArgument(0));
    when(activityRepository.save(any(Activity.class))).thenAnswer(i -> i.getArgument(0));
  }

  private Dependency capturedSavedDependency() {
    ArgumentCaptor<Dependency> captor = ArgumentCaptor.forClass(Dependency.class);
    verify(dependencyRepository).save(captor.capture());
    return captor.getValue();
  }

  private List<Object> capturedEvents() {
    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher, times(2)).publishEvent(captor.capture());
    return captor.getAllValues();
  }

  private void assertNothingSaved() {
    verify(dependencyRepository, never()).save(any(Dependency.class));
    verifyNoInteractions(activityRepository, eventPublisher);
  }

  @Test
  @DisplayName("依存関係を定義したとき、入力内容・Clock由来の日時で保存され、採番したIDを返す")
  void shouldDefineDependency() {
    givenDefinable(List.of());

    SnowflakeId id = service.execute(validCommand().build());

    assertThat(id).isEqualTo(DEPENDENCY_ID);
    Dependency saved = capturedSavedDependency();
    assertThat(saved.getId()).isEqualTo(DEPENDENCY_ID);
    assertThat(saved.getSourceItemId()).isEqualTo(SOURCE_ID);
    assertThat(saved.getTargetItemId()).isEqualTo(TARGET_ID);
    assertThat(saved.getDependencyType()).isEqualTo(DependencyType.BLOCKS);
    assertThat(saved.getDescription()).isEqualTo("APIが無いと画面を作れない");
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getDeletedAt()).isNull();
  }

  @Test
  @DisplayName("依存関係を定義したとき、依存関係追加のアクティビティを依存元に対して記録する")
  void shouldRecordActivity() {
    givenDefinable(List.of());

    service.execute(validCommand().build());

    ArgumentCaptor<Activity> captor = ArgumentCaptor.forClass(Activity.class);
    verify(activityRepository).save(captor.capture());
    Activity activity = captor.getValue();
    assertThat(activity.getId()).isEqualTo(ACTIVITY_ID);
    assertThat(activity.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(activity.getActorId()).isEqualTo(ACTOR_ID);
    assertThat(activity.getActivityType()).isEqualTo(ActivityType.DEPENDENCY_ADDED);
    assertThat(activity.getDescription()).isEqualTo("依存関係を定義: 5001 BLOCKS 5002");
    assertThat(activity.getTargetItemId()).isEqualTo(SOURCE_ID);
    assertThat(activity.getCreatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("依存関係を定義したとき、DependencyDefined、ActivityRecordedの順にイベントを発行する")
  void shouldPublishEvents() {
    givenDefinable(List.of());

    service.execute(validCommand().build());

    List<Object> events = capturedEvents();
    assertThat(events.get(0)).isInstanceOf(DependencyDefined.class);
    DependencyDefined defined = (DependencyDefined) events.get(0);
    assertThat(defined.dependencyId()).isEqualTo(DEPENDENCY_ID);
    assertThat(defined.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(defined.sourceItemId()).isEqualTo(SOURCE_ID);
    assertThat(defined.targetItemId()).isEqualTo(TARGET_ID);
    assertThat(defined.dependencyType()).isEqualTo(DependencyType.BLOCKS);
    assertThat(defined.description()).isEqualTo("APIが無いと画面を作れない");
    assertThat(defined.definedBy()).isEqualTo(ACTOR_ID);
    assertThat(defined.occurredAt()).isEqualTo(FIXED_TIME);
    assertThat(events.get(1)).isInstanceOf(ActivityRecorded.class);
    ActivityRecorded recorded = (ActivityRecorded) events.get(1);
    assertThat(recorded.activityId()).isEqualTo(ACTIVITY_ID);
    assertThat(recorded.activityType()).isEqualTo(ActivityType.DEPENDENCY_ADDED);
    assertThat(recorded.occurredAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("循環しない既存の依存関係があっても、定義できる")
  void shouldDefineWhenNoCycle() {
    givenDefinable(List.of(existing(TARGET_ID, THIRD_ID, DependencyType.BLOCKS)));

    assertThat(service.execute(validCommand().build())).isEqualTo(DEPENDENCY_ID);
  }

  @Test
  @DisplayName("説明を省略したとき、説明なしで定義できる")
  void shouldDefineWithoutDescription() {
    givenDefinable(List.of());

    service.execute(validCommand().description(null).build());

    assertThat(capturedSavedDependency().getDescription()).isNull();
  }

  @Test
  @DisplayName("説明が最大文字数ちょうどのとき、定義できる")
  void shouldAcceptMaxLengthDescription() {
    givenDefinable(List.of());

    service.execute(
        validCommand().description("a".repeat(Dependency.DESCRIPTION_MAX_LENGTH)).build());

    assertThat(capturedSavedDependency().getDescription())
        .hasSize(Dependency.DESCRIPTION_MAX_LENGTH);
  }

  @Test
  @DisplayName("説明が最大文字数を超えるとき、IllegalArgumentExceptionとなり保存しない")
  void shouldRejectTooLongDescription() {
    givenDefinable(List.of());

    assertThatThrownBy(
            () ->
                service.execute(
                    validCommand()
                        .description("a".repeat(Dependency.DESCRIPTION_MAX_LENGTH + 1))
                        .build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSaved();
  }

  @Test
  @DisplayName("必須項目（スプリント・依存元・依存先・種類・操作者）が未指定のとき、IllegalArgumentExceptionとなる")
  void shouldRejectMissingRequired() {
    givenDefinable(List.of());

    assertThatThrownBy(() -> service.execute(validCommand().sprintId(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().sourceItemId(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().targetItemId(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().dependencyType(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(validCommand().actorEmployeeId(null).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSaved();
  }

  @Test
  @DisplayName("依存元と依存先が同じとき、IllegalArgumentExceptionとなり保存しない")
  void shouldRejectSelfDependency() {
    givenDefinable(List.of());

    assertThatThrownBy(() -> service.execute(validCommand().targetItemId(SOURCE_ID).build()))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSaved();
  }

  @Test
  @DisplayName("スプリントが存在しない・論理削除済みのとき、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundWhenSprintMissingOrDeleted() {
    givenDefinable(List.of());
    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("1001");

    when(sprintRepository.findById(SPRINT_ID)).thenReturn(Optional.of(sprint(DELETED_AT)));
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSaved();
  }

  @Test
  @DisplayName("依存元が存在しない・論理削除済み・別スプリント所属のとき、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundWhenSourceInvalid() {
    givenDefinable(List.of());
    when(sprintBacklogItemRepository.findById(SOURCE_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("5001");

    when(sprintBacklogItemRepository.findById(SOURCE_ID))
        .thenReturn(Optional.of(item(SOURCE_ID, SPRINT_ID, DELETED_AT)));
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);

    when(sprintBacklogItemRepository.findById(SOURCE_ID))
        .thenReturn(Optional.of(item(SOURCE_ID, OTHER_SPRINT_ID, null)));
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSaved();
  }

  @Test
  @DisplayName("依存先が存在しない・論理削除済み・別スプリント所属のとき、EntityNotFoundExceptionとなる")
  void shouldThrowNotFoundWhenTargetInvalid() {
    givenDefinable(List.of());
    when(sprintBacklogItemRepository.findById(TARGET_ID)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class)
        .hasMessageContaining("5002");

    when(sprintBacklogItemRepository.findById(TARGET_ID))
        .thenReturn(Optional.of(item(TARGET_ID, SPRINT_ID, DELETED_AT)));
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);

    when(sprintBacklogItemRepository.findById(TARGET_ID))
        .thenReturn(Optional.of(item(TARGET_ID, OTHER_SPRINT_ID, null)));
    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSaved();
  }

  @Test
  @DisplayName("同じ依存元・依存先の依存関係が既にあるとき、IllegalStateExceptionとなり保存しない")
  void shouldRejectDuplicate() {
    givenDefinable(List.of());
    when(dependencyRepository.existsBySourceItemIdAndTargetItemIdAndDeletedAtIsNull(
            SOURCE_ID, TARGET_ID))
        .thenReturn(true);

    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("already");
    assertNothingSaved();
  }

  @Test
  @DisplayName("循環参照になるとき、IllegalStateExceptionとなり保存しない（UC-SP-012 代替フロー4a）")
  void shouldRejectCycle() {
    givenDefinable(
        List.of(
            existing(TARGET_ID, THIRD_ID, DependencyType.BLOCKS),
            existing(THIRD_ID, SOURCE_ID, DependencyType.BLOCKS)));

    assertThatThrownBy(() -> service.execute(validCommand().build()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("Circular");
    assertNothingSaved();
  }
}
