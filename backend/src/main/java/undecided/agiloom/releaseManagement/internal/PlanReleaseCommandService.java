package undecided.agiloom.releaseManagement.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanned;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * リリース計画コマンドサービス（UC-AD-001）。
 *
 * <p>リリース計画（INF-AD-01）を計画中で登録し、EVT-AD-001（{@link ReleasePlanned}）を発行する。計画できるのは対象プロダクトの
 * いずれかのチームの PO または開発者のみで、同じプロダクトにリリース名と対象バージョンが同じ計画は 1 つだけ。
 */
@Service
@Transactional
class PlanReleaseCommandService {

  private final ReleasePlanRepository releasePlanRepository;
  private final ReleasePlanningRoleCheck releasePlanningRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  PlanReleaseCommandService(
      ReleasePlanRepository releasePlanRepository,
      ReleasePlanningRoleCheck releasePlanningRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.releasePlanRepository = releasePlanRepository;
    this.releasePlanningRoleCheck = releasePlanningRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * リリースを計画する。判定は権限（403）→ 重複（409）の順で行い、権限のない操作者に重複の有無を明かさない。
   *
   * @param command 計画内容
   * @return 登録したリリース計画の ID
   * @throws ReleasePlanPermissionDeniedException 操作者が対象プロダクトの PO または開発者でない場合
   * @throws IllegalStateException 同じプロダクトにリリース名と対象バージョンが同じ計画がある場合
   * @throws IllegalArgumentException リリース名・対象バージョンが空白の場合、または最大文字数を超える項目がある場合
   */
  public SnowflakeId execute(PlanReleaseCommand command) {
    SnowflakeId productId = command.productId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    if (!releasePlanningRoleCheck.isProductOwnerOrDeveloper(productId, actorEmployeeId)) {
      throw new ReleasePlanPermissionDeniedException(
          "Only the product owner or a developer of the product can plan a release: product "
              + productId.value());
    }
    if (releasePlanRepository.existsByProductIdAndNameAndTargetVersion(
        productId, command.name(), command.targetVersion())) {
      throw new IllegalStateException(
          "Release plan already exists for the same name and target version: product "
              + productId.value());
    }

    LocalDateTime now = LocalDateTime.now(clock);
    ReleasePlan saved =
        releasePlanRepository.save(
            ReleasePlan.plan(
                snowflakeIdGenerator.nextIdValue(),
                productId,
                command.name(),
                command.targetVersion(),
                command.plannedDate(),
                command.dependencies(),
                actorEmployeeId,
                now));

    eventPublisher.publishEvent(
        new ReleasePlanned(
            saved.getId(),
            saved.getProductId(),
            saved.getName(),
            saved.getTargetVersion(),
            saved.getPlannedDate(),
            saved.getDependencies(),
            saved.getCreatedBy(),
            saved.getCreatedAt()));
    return saved.getId();
  }
}
