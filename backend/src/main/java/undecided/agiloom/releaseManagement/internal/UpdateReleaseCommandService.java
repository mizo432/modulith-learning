package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.agiloom.releaseManagement.spi.ReleaseUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリース更新コマンドサービス（UC-AD-002）。
 *
 * <p>既存のリリース計画（INF-AD-01）のリリース対象・計画日付・依存関係を更新し、EVT-AD-002（{@link ReleaseUpdated}）を発行する。
 * 更新できるのは計画が属するプロダクトのいずれかのチームの PO または開発者のみで、同じプロダクトの別の計画とリリース名・対象バージョンが
 * 重なる更新はできない。
 */
@Service
@Transactional
class UpdateReleaseCommandService {

  private final ReleasePlanRepository releasePlanRepository;
  private final ReleasePlanningRoleCheck releasePlanningRoleCheck;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  UpdateReleaseCommandService(
      ReleasePlanRepository releasePlanRepository,
      ReleasePlanningRoleCheck releasePlanningRoleCheck,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.releasePlanRepository = releasePlanRepository;
    this.releasePlanningRoleCheck = releasePlanningRoleCheck;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * リリースを更新する。判定は計画の存在（404）→ 権限（403）→ 重複（409）の順で行う。権限の判定には保存済みの計画のプロダクトを使い、
   * 権限のない操作者に重複の有無を明かさない。
   *
   * @param command 更新内容
   * @return 更新したリリース計画の ID
   * @throws EntityNotFoundException リリース計画が存在しない場合
   * @throws ReleasePlanPermissionDeniedException 操作者が計画のプロダクトの PO または開発者でない場合
   * @throws IllegalStateException 同じプロダクトの別の計画とリリース名・対象バージョンが重なる場合
   * @throws IllegalArgumentException リリース名・対象バージョンが空白の場合、または最大文字数を超える項目がある場合
   */
  public SnowflakeId execute(UpdateReleaseCommand command) {
    SnowflakeId releasePlanId = command.releasePlanId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    ReleasePlan plan =
        releasePlanRepository
            .findById(releasePlanId)
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Release plan not found: " + releasePlanId.value()));
    SnowflakeId productId = plan.getProductId();

    if (!releasePlanningRoleCheck.isProductOwnerOrDeveloper(productId, actorEmployeeId)) {
      throw new ReleasePlanPermissionDeniedException(
          "Only the product owner or a developer of the product can update a release: product "
              + productId.value());
    }
    if (releasePlanRepository.existsByProductIdAndNameAndTargetVersionAndIdNot(
        productId, command.name(), command.targetVersion(), releasePlanId)) {
      throw new IllegalStateException(
          "Release plan already exists for the same name and target version: product "
              + productId.value());
    }

    plan.update(
        command.name(),
        command.targetVersion(),
        command.plannedDate(),
        command.dependencies(),
        LocalDateTime.now(clock));
    ReleasePlan saved = releasePlanRepository.save(plan);

    eventPublisher.publishEvent(
        new ReleaseUpdated(
            saved.getId(),
            saved.getProductId(),
            saved.getName(),
            saved.getTargetVersion(),
            saved.getPlannedDate(),
            saved.getDependencies(),
            actorEmployeeId,
            saved.getUpdatedAt()));
    return saved.getId();
  }
}
