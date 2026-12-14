package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetricUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標更新コマンドサービス（UC-AD-011）。
 *
 * <p>リリース計画（INF-AD-01）に属する成功指標（INF-AD-05）の目標値・測定方法・測定頻度を置き換え、EVT-AD-008
 * （{@link ReleaseSuccessMetricUpdated}）を発行する。更新できるのは計画が属するプロダクトのいずれかのチームの PO のみ
 * （BUC-AD-05 制約2）で、終端状態（達成）の成功指標は更新できない（docs/plans/issue-784-plan.md U2）。
 */
@Service
@Transactional
class UpdateReleaseSuccessMetricCommandService {

  private final ReleasePlanRepository releasePlanRepository;
  private final ReleaseSuccessMetricRepository releaseSuccessMetricRepository;
  private final ReleasePlanningRoleCheck releasePlanningRoleCheck;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  UpdateReleaseSuccessMetricCommandService(
      ReleasePlanRepository releasePlanRepository,
      ReleaseSuccessMetricRepository releaseSuccessMetricRepository,
      ReleasePlanningRoleCheck releasePlanningRoleCheck,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.releasePlanRepository = releasePlanRepository;
    this.releaseSuccessMetricRepository = releaseSuccessMetricRepository;
    this.releasePlanningRoleCheck = releasePlanningRoleCheck;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 成功指標を更新する。判定は計画の存在（404）→ 権限（403）→ 計画に属する成功指標の存在（404）→ 終端状態（409）の順で行う。
   * 権限の判定には保存済みの計画のプロダクトを使い、権限のない操作者に成功指標の有無を明かさない。
   *
   * @param command 更新内容
   * @return 更新した成功指標の ID
   * @throws EntityNotFoundException リリース計画が存在しない場合、または計画に指定した成功指標が存在しない場合
   * @throws ReleasePlanPermissionDeniedException 操作者が計画のプロダクトの PO でない場合
   * @throws IllegalStateException 成功指標が終端状態（達成）の場合、または同時の更新と競合した場合
   * @throws IllegalArgumentException 入力がドメインの規則に反する場合（空白、最大文字数の超過、測定頻度の形式、1 未満の目標値）
   */
  public SnowflakeId execute(UpdateReleaseSuccessMetricCommand command) {
    SnowflakeId releasePlanId = command.releasePlanId();
    SnowflakeId successMetricId = command.successMetricId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    ReleasePlan plan = ReleasePlanLookup.getExisting(releasePlanRepository, releasePlanId);
    ReleasePlanningPermissions.requireProductOwner(
        releasePlanningRoleCheck, plan.getProductId(), actorEmployeeId, "update a success metric");
    ReleaseSuccessMetric metric =
        releaseSuccessMetricRepository
            .findByIdAndReleasePlanId(successMetricId, releasePlanId)
            .orElseThrow(() -> NotFoundExceptions.successMetricOf(releasePlanId, successMetricId));

    metric.update(
        command.targetValue(),
        command.measurementMethod(),
        command.measurementFrequency(),
        LocalDateTime.now(clock));
    ReleaseSuccessMetric saved = saveDetectingConcurrentUpdate(metric);

    eventPublisher.publishEvent(
        new ReleaseSuccessMetricUpdated(
            saved.getId(),
            saved.getReleasePlanId(),
            saved.getTargetValue(),
            saved.getMeasurementMethod(),
            saved.getMeasurementFrequency(),
            actorEmployeeId,
            saved.getUpdatedAt()));
    return saved.getId();
  }

  /**
   * 成功指標を保存し、その場で DB に反映する。同時の更新による version の競合（楽観ロックの失敗）は flush のときに検出し、
   * 成功指標の競合（409）に変換する。既存ハンドラーの計画用メッセージと、DB・ORM のメッセージは応答に含めない。
   */
  private ReleaseSuccessMetric saveDetectingConcurrentUpdate(ReleaseSuccessMetric metric) {
    try {
      return releaseSuccessMetricRepository.saveAndFlush(metric);
    } catch (OptimisticLockingFailureException e) {
      throw new IllegalStateException("Success metric was updated by another request", e);
    }
  }
}
