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
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.agiloom.priorityDecision.spi.ValueEvaluated;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 価値評価コマンドサービス（UC-PR-004 価値を評価する）。
 *
 * <p>要求項目（バックログアイテム）にビジネス価値のスコアを付け、優先順位スコア（INF-PR-02）を登録または更新して、EVT-PR-003
 * （{@link ValueEvaluated}）を発行する。評価できるのは要求項目が属するチームの PO のみ（関連アクター ACT-02、EVT-PR-003 権限要件）で、
 * 要求項目が存在することが前置条件。
 */
@Service
@Transactional
class EvaluateValueCommandService {

  private final PriorityScoreRepository priorityScoreRepository;
  private final PriorityDecisionBacklogItemQuery backlogItemQuery;
  private final PriorityDecisionRoleCheck priorityDecisionRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  EvaluateValueCommandService(
      PriorityScoreRepository priorityScoreRepository,
      PriorityDecisionBacklogItemQuery backlogItemQuery,
      PriorityDecisionRoleCheck priorityDecisionRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.priorityScoreRepository = priorityScoreRepository;
    this.backlogItemQuery = backlogItemQuery;
    this.priorityDecisionRoleCheck = priorityDecisionRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 要求項目の価値を評価する。判定は要求項目があること（404）→ 所属チームの PO であること（403）→ 価値スコアの範囲（400）の順で
   * 行う。PO の判定に要求項目の所属チームが要るため、評価基準の操作（403 → 404）と順が違う（docs/plans/issue-1019-plan.md D2）。
   * スコアがなければ作り、あれば同じスコアを評価し直す（INF-PR-02 単一性、D9）。
   *
   * @param command 評価の内容
   * @return 保存した優先順位スコア
   * @throws EntityNotFoundException 要求項目が存在しない場合
   * @throws PriorityDecisionPermissionDeniedException 操作者が要求項目の所属チームの PO でない場合
   * @throws IllegalArgumentException 価値スコアが範囲外の場合
   * @throws PriorityScoreConflictException 同じ要求項目の評価と同時に保存して競合した場合
   */
  public PriorityScore execute(EvaluateValueCommand command) {
    SnowflakeId backlogItemId = command.backlogItemId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    SnowflakeId scrumTeamId =
        backlogItemQuery
            .findScrumTeamId(backlogItemId)
            .orElseThrow(() -> NotFoundExceptions.backlogItemOf(backlogItemId));
    PriorityDecisionPermissions.requireProductOwnerOfTeam(
        priorityDecisionRoleCheck, scrumTeamId, actorEmployeeId, "evaluate value");

    LocalDateTime evaluatedAt = LocalDateTime.now(clock);
    Optional<PriorityScore> existing = priorityScoreRepository.findByBacklogItemId(backlogItemId);
    PriorityScore score;
    if (existing.isPresent()) {
      score = existing.get();
      score.reevaluate(command.valueScore(), actorEmployeeId, evaluatedAt);
    } else {
      score =
          PriorityScore.evaluate(
              snowflakeIdGenerator.nextIdValue(),
              backlogItemId,
              command.valueScore(),
              actorEmployeeId,
              evaluatedAt);
    }
    PriorityScore saved = saveDetectingConcurrentEvaluation(score);

    eventPublisher.publishEvent(
        new ValueEvaluated(
            saved.getId(),
            saved.getBacklogItemId(),
            saved.getValueScore(),
            saved.getEvaluatedBy(),
            saved.getEvaluatedAt()));
    return saved;
  }

  /**
   * 優先順位スコアを保存し、その場で DB に反映する。同じ要求項目の評価が同時に行われると、既存のスコアでは version の競合（楽観ロックの
   * 失敗）、スコアがない状態では一意制約（uk_priority_scores_backlog_item）の違反になる。どちらも同時の評価として
   * {@link PriorityScoreConflictException} に変換し、評価基準の競合（2003・2005）と区別する（D7）。DB・ORM のメッセージは例外の
   * メッセージに含めない。
   */
  private PriorityScore saveDetectingConcurrentEvaluation(PriorityScore score) {
    try {
      return priorityScoreRepository.saveAndFlush(score);
    } catch (OptimisticLockingFailureException | DataIntegrityViolationException e) {
      throw new PriorityScoreConflictException(
          "Value score of the backlog item was evaluated by another request", e);
    }
  }
}
