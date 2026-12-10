package undecided.agiloom.sprintExecution.internal.command;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.ActivityRepository;
import undecided.agiloom.sprintExecution.internal.DependencyRepository;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.internal.domain.DependencyCycleDetector;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.agiloom.sprintExecution.spi.DependencyDefined;
import undecided.agiloom.sprintExecution.spi.DependencyType;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 依存関係定義コマンドサービス（UC-SP-012）。
 *
 * <p>同一スプリントの Sprint Backlog項目（INF-SP-03）間に依存関係（INF-SP-05）を登録し、アクティビティ
 * （INF-SP-07、DEPENDENCY_ADDED）を記録する。登録後に EVT-SP-010（{@link DependencyDefined}）、記録後に
 * EVT-SP-016（{@link ActivityRecorded}）を発行する。循環する依存関係は定義できない（BR-SP-03）。
 */
@Service
@Transactional
public class DefineDependencyCommandService {

  private final SprintRepository sprintRepository;
  private final SprintBacklogItemRepository sprintBacklogItemRepository;
  private final DependencyRepository dependencyRepository;
  private final ActivityRepository activityRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public DefineDependencyCommandService(
      SprintRepository sprintRepository,
      SprintBacklogItemRepository sprintBacklogItemRepository,
      DependencyRepository dependencyRepository,
      ActivityRepository activityRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintRepository = sprintRepository;
    this.sprintBacklogItemRepository = sprintBacklogItemRepository;
    this.dependencyRepository = dependencyRepository;
    this.activityRepository = activityRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 依存関係を定義する。
   *
   * @param command 定義内容
   * @return 定義した依存関係のID
   * @throws IllegalArgumentException 入力が不足・不正な場合（自分自身への依存を含む）
   * @throws EntityNotFoundException 対象スプリント、依存元・依存先の Sprint Backlog項目が存在しない
   *     （論理削除済み・別スプリント所属を含む）場合
   * @throws IllegalStateException 同じ依存元・依存先の依存関係が既にある、または循環参照になる場合
   */
  public SnowflakeId execute(@NonNull DefineDependencyCommand command) {
    SnowflakeId sprintId = require(command.getSprintId(), "sprintId");
    SnowflakeId sourceItemId = require(command.getSourceItemId(), "sourceItemId");
    SnowflakeId targetItemId = require(command.getTargetItemId(), "targetItemId");
    DependencyType dependencyType = require(command.getDependencyType(), "dependencyType");
    SnowflakeId actorId = require(command.getActorEmployeeId(), "actorEmployeeId");
    String description = checkDescription(command.getDescription());
    if (sourceItemId.equals(targetItemId)) {
      throw new IllegalArgumentException(
          "Dependency source and target must be different: " + sourceItemId.value());
    }

    sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
    requireItem(sprintId, sourceItemId);
    requireItem(sprintId, targetItemId);

    if (dependencyRepository.existsBySourceItemIdAndTargetItemIdAndDeletedAtIsNull(
        sourceItemId, targetItemId)) {
      throw new IllegalStateException(
          "Dependency already exists: " + sourceItemId.value() + " -> " + targetItemId.value());
    }
    List<SnowflakeId> sprintItemIds =
        sprintBacklogItemRepository.findBySprintId(sprintId).stream()
            .filter(item -> item.getDeletedAt() == null)
            .map(SprintBacklogItem::getId)
            .toList();
    List<Dependency> existing =
        dependencyRepository.findBySourceItemIdInAndDeletedAtIsNull(sprintItemIds);
    if (DependencyCycleDetector.createsCycle(existing, sourceItemId, targetItemId, dependencyType)) {
      throw new IllegalStateException(
          "Circular dependency is not allowed: "
              + sourceItemId.value()
              + " "
              + dependencyType
              + " "
              + targetItemId.value());
    }

    LocalDateTime now = LocalDateTime.now(clock);
    Dependency saved =
        dependencyRepository.save(
            Dependency.create(
                snowflakeIdGenerator.nextIdValue(),
                sourceItemId,
                targetItemId,
                dependencyType,
                description,
                now,
                now,
                null));

    Activity activity =
        activityRepository.save(
            Activity.create(
                snowflakeIdGenerator.nextIdValue(),
                sprintId,
                actorId,
                ActivityType.DEPENDENCY_ADDED,
                "依存関係を定義: "
                    + sourceItemId.value()
                    + " "
                    + dependencyType
                    + " "
                    + targetItemId.value(),
                sourceItemId,
                now));

    eventPublisher.publishEvent(
        new DependencyDefined(
            saved.getId(),
            sprintId,
            saved.getSourceItemId(),
            saved.getTargetItemId(),
            saved.getDependencyType(),
            saved.getDescription(),
            actorId,
            now));
    eventPublisher.publishEvent(
        new ActivityRecorded(
            activity.getId(),
            activity.getSprintId(),
            activity.getActorId(),
            activity.getActivityType(),
            activity.getDescription(),
            activity.getTargetItemId(),
            now));
    return saved.getId();
  }

  private void requireItem(SnowflakeId sprintId, SnowflakeId itemId) {
    sprintBacklogItemRepository
        .findById(itemId)
        .filter(found -> found.getDeletedAt() == null)
        .filter(found -> sprintId.equals(found.getSprintId()))
        .orElseThrow(
            () -> new EntityNotFoundException("Sprint Backlog item not found: " + itemId.value()));
  }

  /** 説明は任意・最大 {@link Dependency#DESCRIPTION_MAX_LENGTH} 文字。 */
  private static @Nullable String checkDescription(@Nullable String description) {
    if (description != null && description.length() > Dependency.DESCRIPTION_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Dependency description must be at most "
              + Dependency.DESCRIPTION_MAX_LENGTH
              + " characters");
    }
    return description;
  }

  private static <T> T require(@Nullable T value, String name) {
    if (value == null) {
      throw new IllegalArgumentException("Dependency " + name + " must not be null");
    }
    return value;
  }
}
