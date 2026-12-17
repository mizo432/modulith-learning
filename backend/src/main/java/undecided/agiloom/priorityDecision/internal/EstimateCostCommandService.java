package undecided.agiloom.priorityDecision.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.priorityDecision.spi.CostEstimate;
import undecided.agiloom.priorityDecision.spi.CostEstimated;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionBacklogItemQuery;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * コスト見積りコマンドサービス（UC-PR-007 コストを見積もる）。
 *
 * <p>要求項目（バックログアイテム）の実装コストと維持コストを見積もり、コスト見積り（INF-PR-05）を登録または更新して、EVT-PR-006
 * （{@link CostEstimated}）を発行する。見積もれるのは要求項目が属するチームの開発者だけ（関連アクター ACT-04、BUC-PR-02
 * アクティビティ4、EVT-PR-006 権限要件、docs/plans/issue-1022-plan.md M2）で、要求項目が存在することが前置条件。価値の評価など
 * ほかの評価が先にあることは条件にしない。
 */
@Service
@Transactional
class EstimateCostCommandService {

  private static final String CONFLICT_MESSAGE =
      "Cost of the backlog item was estimated by another request";

  private final CostEstimateRepository costEstimateRepository;
  private final PriorityDecisionBacklogItemQuery backlogItemQuery;
  private final PriorityDecisionRoleCheck priorityDecisionRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  EstimateCostCommandService(
      CostEstimateRepository costEstimateRepository,
      PriorityDecisionBacklogItemQuery backlogItemQuery,
      PriorityDecisionRoleCheck priorityDecisionRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.costEstimateRepository = costEstimateRepository;
    this.backlogItemQuery = backlogItemQuery;
    this.priorityDecisionRoleCheck = priorityDecisionRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 要求項目のコストを見積もる。判定は要求項目があること（404）→ 所属チームの開発者であること（403）の順で行う。見積りがなければ作り、
   * あれば同じ見積りを見積もり直す（docs/plans/issue-1022-plan.md M6・M10）。イベントは保存した見積りの値から作る。
   *
   * @param command 見積もりの内容
   * @return 保存したコスト見積り
   * @throws EntityNotFoundException 要求項目が存在しない場合
   * @throws PriorityDecisionPermissionDeniedException 操作者が要求項目の所属チームの開発者でない場合
   * @throws CostEstimateConflictException 同じ要求項目の見積もりと同時に保存して競合した場合
   */
  public CostEstimate execute(EstimateCostCommand command) {
    SnowflakeId backlogItemId = command.backlogItemId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    PriorityDecisionPermissions.requireDeveloperOfBacklogItemTeam(
        priorityDecisionRoleCheck, backlogItemQuery, backlogItemId, actorEmployeeId, "estimate cost");

    LocalDateTime estimatedAt = LocalDateTime.now(clock);
    Optional<CostEstimate> existing = costEstimateRepository.findByBacklogItemId(backlogItemId);
    CostEstimate estimate;
    if (existing.isPresent()) {
      estimate = existing.get();
      estimate.reestimate(
          command.implementationCost(),
          command.maintenanceCost(),
          command.costUnit(),
          actorEmployeeId,
          estimatedAt);
    } else {
      estimate =
          CostEstimate.estimate(
              snowflakeIdGenerator.nextIdValue(),
              backlogItemId,
              command.implementationCost(),
              command.maintenanceCost(),
              command.costUnit(),
              actorEmployeeId,
              estimatedAt);
    }
    CostEstimate saved = saveDetectingConcurrentEstimation(estimate);

    eventPublisher.publishEvent(
        new CostEstimated(
            saved.getId(),
            saved.getBacklogItemId(),
            saved.getImplementationCost(),
            saved.getMaintenanceCost(),
            saved.getCostUnit(),
            saved.getEstimatedBy(),
            saved.getEstimatedAt()));
    return saved;
  }

  /**
   * コスト見積りを保存し、その場で DB に反映する。同じ要求項目の見積もりが同時に行われると、既存の見積りでは version の競合（楽観ロック
   * の失敗）、見積りがない状態では一意制約（uk_cost_estimates_backlog_item）の違反になる。どちらも同時の見積もりとして
   * {@link CostEstimateConflictException} に変換し、ほかの操作の競合（2003・2005〜2008）と区別する。DB・ORM のメッセージは例外の
   * メッセージに含めない。
   */
  private CostEstimate saveDetectingConcurrentEstimation(CostEstimate estimate) {
    try {
      return costEstimateRepository.saveAndFlush(estimate);
    } catch (OptimisticLockingFailureException | DataIntegrityViolationException e) {
      throw new CostEstimateConflictException(CONFLICT_MESSAGE, e);
    }
  }
}
