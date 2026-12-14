package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetricDefined;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 成功指標定義コマンドサービス（UC-AD-010）。
 *
 * <p>既存のリリース計画（INF-AD-01）に成功指標（INF-AD-05）を定義済で登録し、EVT-AD-007（{@link ReleaseSuccessMetricDefined}）を
 * 発行する。定義できるのは計画が属するプロダクトのいずれかのチームの PO のみ（BUC-AD-05 制約2）で、同じ計画の中で指標名は一意
 * （INF-AD-05 同一性、docs/plans/issue-783-plan.md R6）。
 */
@Service
@Transactional
class DefineReleaseSuccessMetricCommandService {

  private final ReleasePlanRepository releasePlanRepository;
  private final ReleaseSuccessMetricRepository releaseSuccessMetricRepository;
  private final ReleasePlanningRoleCheck releasePlanningRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  DefineReleaseSuccessMetricCommandService(
      ReleasePlanRepository releasePlanRepository,
      ReleaseSuccessMetricRepository releaseSuccessMetricRepository,
      ReleasePlanningRoleCheck releasePlanningRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.releasePlanRepository = releasePlanRepository;
    this.releaseSuccessMetricRepository = releaseSuccessMetricRepository;
    this.releasePlanningRoleCheck = releasePlanningRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 成功指標を定義する。判定は計画の存在（404）→ 権限（403）→ 同一性（409）の順で行う。権限の判定には保存済みの計画の
   * プロダクトを使い、権限のない操作者に同じ指標名の有無を明かさない。
   *
   * @param command 定義内容
   * @return 登録した成功指標の ID
   * @throws EntityNotFoundException リリース計画が存在しない場合
   * @throws ReleasePlanPermissionDeniedException 操作者が計画のプロダクトの PO でない場合
   * @throws IllegalStateException 計画に同じ指標名の成功指標がすでにある場合（同時の定義による一意制約違反を含む）
   * @throws IllegalArgumentException 入力がドメインの規則に反する場合（空白、最大文字数の超過、測定頻度の形式、1 未満の目標値）
   */
  public SnowflakeId execute(DefineReleaseSuccessMetricCommand command) {
    SnowflakeId releasePlanId = command.releasePlanId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    ReleasePlan plan = ReleasePlanLookup.getExisting(releasePlanRepository, releasePlanId);
    ReleasePlanningPermissions.requireProductOwner(
        releasePlanningRoleCheck, plan.getProductId(), actorEmployeeId, "define a success metric");
    if (releaseSuccessMetricRepository.existsByReleasePlanIdAndName(releasePlanId, command.name())) {
      throw alreadyExists(releasePlanId, command.name(), null);
    }

    ReleaseSuccessMetric saved =
        saveDetectingConcurrentDefinition(
            ReleaseSuccessMetric.define(
                snowflakeIdGenerator.nextIdValue(),
                releasePlanId,
                command.name(),
                command.targetValue(),
                command.measurementMethod(),
                command.measurementFrequency(),
                command.unit(),
                actorEmployeeId,
                LocalDateTime.now(clock)));

    eventPublisher.publishEvent(
        new ReleaseSuccessMetricDefined(
            saved.getId(),
            saved.getReleasePlanId(),
            saved.getName(),
            saved.getTargetValue(),
            saved.getMeasurementMethod(),
            saved.getMeasurementFrequency(),
            saved.getUnit(),
            saved.getCreatedBy(),
            saved.getCreatedAt()));
    return saved.getId();
  }

  /**
   * 成功指標を保存し、その場で DB に反映する。同じ計画・同じ指標名の同時の定義は一意制約
   * （uk_release_success_metrics_plan_name）の違反として flush のときに検出し、同一性の違反（409）に変換する。DB のメッセージは
   * 応答に含めない。
   */
  private ReleaseSuccessMetric saveDetectingConcurrentDefinition(ReleaseSuccessMetric metric) {
    try {
      return releaseSuccessMetricRepository.saveAndFlush(metric);
    } catch (DataIntegrityViolationException e) {
      throw alreadyExists(metric.getReleasePlanId(), metric.getName(), e);
    }
  }

  private static IllegalStateException alreadyExists(
      SnowflakeId releasePlanId, String name, @Nullable Throwable cause) {
    return new IllegalStateException(
        "Success metric already exists: release plan " + releasePlanId.value() + ", name " + name,
        cause);
  }
}
