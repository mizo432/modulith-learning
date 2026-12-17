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
import undecided.agiloom.priorityDecision.spi.PriorityDecisionBacklogItemQuery;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.agiloom.priorityDecision.spi.RiskAssessment;
import undecided.agiloom.priorityDecision.spi.RiskEvaluated;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * リスク評価コマンドサービス（UC-PR-006 リスクを評価する）。
 *
 * <p>要求項目（バックログアイテム）のリスクを評価し、リスク評価結果（INF-PR-04）を登録または更新して、EVT-PR-005
 * （{@link RiskEvaluated}）を発行する。評価できるのは要求項目が属するチームの PO と開発者（関連アクター ACT-02・ACT-04、BUC-PR-02
 * アクティビティ3、EVT-PR-005 権限要件）で、要求項目が存在することが前置条件。価値の評価や Kano 分類が先にあることは条件にしない。
 */
@Service
@Transactional
class EvaluateRiskCommandService {

  private static final String CONFLICT_MESSAGE =
      "Risk of the backlog item was evaluated by another request";

  private final RiskAssessmentRepository riskAssessmentRepository;
  private final PriorityDecisionBacklogItemQuery backlogItemQuery;
  private final PriorityDecisionRoleCheck priorityDecisionRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  EvaluateRiskCommandService(
      RiskAssessmentRepository riskAssessmentRepository,
      PriorityDecisionBacklogItemQuery backlogItemQuery,
      PriorityDecisionRoleCheck priorityDecisionRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.riskAssessmentRepository = riskAssessmentRepository;
    this.backlogItemQuery = backlogItemQuery;
    this.priorityDecisionRoleCheck = priorityDecisionRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 要求項目のリスクを評価する。判定は要求項目があること（404）→ 所属チームの PO または開発者であること（403）の順で行う。評価結果が
   * なければ作り、あれば同じ評価結果を評価し直す（docs/plans/issue-1021-plan.md M7）。イベントは保存した評価結果の値から作る。
   *
   * @param command 評価の内容
   * @return 保存したリスク評価結果
   * @throws EntityNotFoundException 要求項目が存在しない場合
   * @throws PriorityDecisionPermissionDeniedException 操作者が要求項目の所属チームの PO でも開発者でもない場合
   * @throws RiskAssessmentConflictException 同じ要求項目の評価と同時に保存して競合した場合
   */
  public RiskAssessment execute(EvaluateRiskCommand command) {
    SnowflakeId backlogItemId = command.backlogItemId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    PriorityDecisionPermissions.requireProductOwnerOrDeveloperOfBacklogItemTeam(
        priorityDecisionRoleCheck,
        backlogItemQuery,
        backlogItemId,
        actorEmployeeId,
        "evaluate risk");

    LocalDateTime evaluatedAt = LocalDateTime.now(clock);
    Optional<RiskAssessment> existing = riskAssessmentRepository.findByBacklogItemId(backlogItemId);
    RiskAssessment assessment;
    if (existing.isPresent()) {
      assessment = existing.get();
      assessment.reevaluate(
          command.riskLevel(),
          command.probability(),
          command.impact(),
          actorEmployeeId,
          evaluatedAt);
    } else {
      assessment =
          RiskAssessment.evaluate(
              snowflakeIdGenerator.nextIdValue(),
              backlogItemId,
              command.riskLevel(),
              command.probability(),
              command.impact(),
              actorEmployeeId,
              evaluatedAt);
    }
    RiskAssessment saved = saveDetectingConcurrentEvaluation(assessment);

    eventPublisher.publishEvent(
        new RiskEvaluated(
            saved.getId(),
            saved.getBacklogItemId(),
            saved.getRiskLevel(),
            saved.getEvaluatedBy(),
            saved.getEvaluatedAt()));
    return saved;
  }

  /**
   * リスク評価結果を保存し、その場で DB に反映する。同じ要求項目の評価が同時に行われると、既存の評価結果では version の競合（楽観ロック
   * の失敗）、評価結果がない状態では一意制約（uk_risk_assessments_backlog_item）の違反になる。どちらも同時の評価として
   * {@link RiskAssessmentConflictException} に変換し、評価基準（2003・2005）・価値の評価（2006）・Kano 分類（2007）の競合と区別する。
   * DB・ORM のメッセージは例外のメッセージに含めない。
   */
  private RiskAssessment saveDetectingConcurrentEvaluation(RiskAssessment assessment) {
    try {
      return riskAssessmentRepository.saveAndFlush(assessment);
    } catch (OptimisticLockingFailureException | DataIntegrityViolationException e) {
      throw new RiskAssessmentConflictException(CONFLICT_MESSAGE, e);
    }
  }
}
