package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Objects;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.agiloom.releaseManagement.spi.ImprovementActionUpdated;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprint;
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprintQuery;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション更新コマンドサービス（UC-AD-020）。
 *
 * <p>レトロスペクティブに属する改善アクション（INF-AD-09）の進捗と状態を修正し、EVT-AD-013（{@link ImprovementActionUpdated}）を
 * 発行する。更新できるのは、レトロスペクティブのスプリントが属するプロダクトのいずれかのチームの SM または開発者のみ（UC-AD-020
 * 関連アクター ACT-03・ACT-04、BUC-AD-08 制約2）。権限の判定に使うプロダクトは、記録（UC-AD-019）と同じくレトロスペクティブ →
 * スプリント（spi のポート {@link RetrospectiveTargetSprintQuery}）の順に辿って得る（docs/plans/issue-793-plan.md）。
 */
@Service
@Transactional
class UpdateImprovementActionCommandService {

  private final RetrospectiveRepository retrospectiveRepository;
  private final RetrospectiveTargetSprintQuery retrospectiveTargetSprintQuery;
  private final ImprovementActionRepository improvementActionRepository;
  private final ReleasePlanningRoleCheck releasePlanningRoleCheck;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  UpdateImprovementActionCommandService(
      RetrospectiveRepository retrospectiveRepository,
      RetrospectiveTargetSprintQuery retrospectiveTargetSprintQuery,
      ImprovementActionRepository improvementActionRepository,
      ReleasePlanningRoleCheck releasePlanningRoleCheck,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.retrospectiveRepository = retrospectiveRepository;
    this.retrospectiveTargetSprintQuery = retrospectiveTargetSprintQuery;
    this.improvementActionRepository = improvementActionRepository;
    this.releasePlanningRoleCheck = releasePlanningRoleCheck;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 改善アクションを更新する。判定はレトロスペクティブの存在（404）→ スプリントの存在（404）→ 権限（403）→ レトロスペクティブに
   * 属する改善アクションの存在（404）→ 終端状態・状態遷移（409）／進捗の入力規則（400）の順で行う。権限のない操作者に改善アクション
   * の有無を明かさない。
   *
   * @param command 更新内容
   * @return 更新した改善アクションの ID
   * @throws EntityNotFoundException レトロスペクティブ、そのスプリント（論理削除済みを含む）、またはレトロスペクティブに指定した
   *     改善アクションが存在しない場合
   * @throws ReleasePlanPermissionDeniedException 操作者がプロダクトの SM または開発者でない場合
   * @throws IllegalStateException 改善アクションが終端状態（効果確認中）の場合、状態遷移ルールに反する場合、または同時の更新と
   *     競合した場合
   * @throws IllegalArgumentException 進捗が空白だけの場合、または最大文字数を超える場合
   */
  public SnowflakeId execute(UpdateImprovementActionCommand command) {
    SnowflakeId retrospectiveId = command.retrospectiveId();
    SnowflakeId improvementActionId = command.improvementActionId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    Retrospective retrospective =
        retrospectiveRepository
            .findById(retrospectiveId)
            .orElseThrow(() -> NotFoundExceptions.retrospective(retrospectiveId));
    SnowflakeId sprintId = retrospective.getSprintId();
    RetrospectiveTargetSprint sprint =
        retrospectiveTargetSprintQuery
            .findById(sprintId)
            .orElseThrow(() -> NotFoundExceptions.sprint(sprintId));
    ReleasePlanningPermissions.requireScrumMasterOrDeveloper(
        releasePlanningRoleCheck,
        sprint.productId(),
        actorEmployeeId,
        "update an improvement action");
    ImprovementAction action =
        improvementActionRepository
            .findByIdAndRetrospectiveId(improvementActionId, retrospectiveId)
            .orElseThrow(
                () -> NotFoundExceptions.improvementActionOf(retrospectiveId, improvementActionId));

    action.update(command.progress(), command.status(), LocalDateTime.now(clock));
    ImprovementAction saved = saveDetectingConcurrentUpdate(action);

    eventPublisher.publishEvent(
        new ImprovementActionUpdated(
            saved.getId(),
            saved.getRetrospectiveId(),
            Objects.requireNonNull(saved.getProgress()),
            saved.getStatus(),
            actorEmployeeId,
            saved.getUpdatedAt()));
    return saved.getId();
  }

  /**
   * 改善アクションを保存し、その場で DB に反映する。同時の更新による version の競合（楽観ロックの失敗）は flush のときに検出し、
   * 改善アクションの競合（409）に変換する。既存ハンドラーのリリース計画用メッセージと、DB・ORM のメッセージは応答に含めない。
   */
  private ImprovementAction saveDetectingConcurrentUpdate(ImprovementAction action) {
    try {
      return improvementActionRepository.saveAndFlush(action);
    } catch (OptimisticLockingFailureException e) {
      throw new IllegalStateException("Improvement action was updated by another request", e);
    }
  }
}
