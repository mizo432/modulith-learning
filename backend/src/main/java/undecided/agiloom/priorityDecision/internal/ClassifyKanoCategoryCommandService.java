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
import undecided.agiloom.priorityDecision.spi.KanoClassificationResult;
import undecided.agiloom.priorityDecision.spi.KanoClassified;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionBacklogItemQuery;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Kano 分類コマンドサービス（UC-PR-005 Kano分類を行う）。
 *
 * <p>要求項目（バックログアイテム）を Kano カテゴリに分類し、Kano 分類結果（INF-PR-03）を登録または更新して、EVT-PR-004
 * （{@link KanoClassified}）を発行する。分類できるのは要求項目が属するチームの PO のみ（関連アクター ACT-02、EVT-PR-004 権限要件）で、
 * 要求項目が存在することが前置条件。価値の評価や評価基準が先にあることは条件にしない（docs/plans/issue-1020-plan.md D11）。
 */
@Service
@Transactional
class ClassifyKanoCategoryCommandService {

  private static final String CONFLICT_MESSAGE =
      "Kano category of the backlog item was classified by another request";

  private final KanoClassificationResultRepository kanoClassificationResultRepository;
  private final PriorityDecisionBacklogItemQuery backlogItemQuery;
  private final PriorityDecisionRoleCheck priorityDecisionRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  ClassifyKanoCategoryCommandService(
      KanoClassificationResultRepository kanoClassificationResultRepository,
      PriorityDecisionBacklogItemQuery backlogItemQuery,
      PriorityDecisionRoleCheck priorityDecisionRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.kanoClassificationResultRepository = kanoClassificationResultRepository;
    this.backlogItemQuery = backlogItemQuery;
    this.priorityDecisionRoleCheck = priorityDecisionRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 要求項目を Kano カテゴリに分類する。判定は要求項目があること（404）→ 所属チームの PO であること（403）の順で行う
   * （docs/plans/issue-1020-plan.md D3）。分類結果がなければ作り、あれば同じ分類結果を分類し直す（INF-PR-03 単一性、BR-PR-03、D8）。
   * イベントは保存した分類結果の値から作る（D10）。
   *
   * @param command 分類の内容
   * @return 保存した Kano 分類結果
   * @throws EntityNotFoundException 要求項目が存在しない場合
   * @throws PriorityDecisionPermissionDeniedException 操作者が要求項目の所属チームの PO でない場合
   * @throws KanoClassificationConflictException 同じ要求項目の分類と同時に保存して競合した場合
   */
  public KanoClassificationResult execute(ClassifyKanoCategoryCommand command) {
    SnowflakeId backlogItemId = command.backlogItemId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    PriorityDecisionPermissions.requireProductOwnerOfBacklogItemTeam(
        priorityDecisionRoleCheck,
        backlogItemQuery,
        backlogItemId,
        actorEmployeeId,
        "classify kano category");

    LocalDateTime evaluatedAt = LocalDateTime.now(clock);
    Optional<KanoClassificationResult> existing =
        kanoClassificationResultRepository.findByBacklogItemId(backlogItemId);
    KanoClassificationResult result;
    if (existing.isPresent()) {
      result = existing.get();
      result.reclassify(command.kanoCategory(), actorEmployeeId, evaluatedAt);
    } else {
      result =
          KanoClassificationResult.classify(
              snowflakeIdGenerator.nextIdValue(),
              backlogItemId,
              command.kanoCategory(),
              actorEmployeeId,
              evaluatedAt);
    }
    KanoClassificationResult saved = saveDetectingConcurrentClassification(result);

    eventPublisher.publishEvent(
        new KanoClassified(
            saved.getId(),
            saved.getBacklogItemId(),
            saved.getKanoCategory(),
            saved.getEvaluatedBy(),
            saved.getEvaluatedAt()));
    return saved;
  }

  /**
   * Kano 分類結果を保存し、その場で DB に反映する。同じ要求項目の分類が同時に行われると、既存の分類結果では version の競合（楽観ロック
   * の失敗）、分類結果がない状態では一意制約（uk_kano_classification_results_backlog_item）の違反になる。どちらも同時の分類として
   * {@link KanoClassificationConflictException} に変換し、評価基準（2003・2005）・価値の評価（2006）の競合と区別する（D7）。DB・ORM の
   * メッセージは例外のメッセージに含めない。
   */
  private KanoClassificationResult saveDetectingConcurrentClassification(
      KanoClassificationResult result) {
    try {
      return kanoClassificationResultRepository.saveAndFlush(result);
    } catch (OptimisticLockingFailureException | DataIntegrityViolationException e) {
      throw new KanoClassificationConflictException(CONFLICT_MESSAGE, e);
    }
  }
}
