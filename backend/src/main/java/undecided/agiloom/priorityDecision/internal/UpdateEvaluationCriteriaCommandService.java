package undecided.agiloom.priorityDecision.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteriaUpdated;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 評価基準更新コマンドサービス（UC-PR-002 評価基準を更新する）。
 *
 * <p>プロダクトの評価基準（INF-PR-01）の評価項目と重みを更新し、変更理由と更新日時を持つ EVT-PR-002
 * （{@link EvaluationCriteriaUpdated}）を発行する。更新できるのはプロダクトのいずれかのチームの PO のみ（関連アクター ACT-02、
 * EVT-PR-002 権限要件）で、評価基準が定義済みであることが前置条件。
 */
@Service
@Transactional
class UpdateEvaluationCriteriaCommandService {

  private final EvaluationCriteriaRepository evaluationCriteriaRepository;
  private final PriorityDecisionRoleCheck priorityDecisionRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  UpdateEvaluationCriteriaCommandService(
      EvaluationCriteriaRepository evaluationCriteriaRepository,
      PriorityDecisionRoleCheck priorityDecisionRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.evaluationCriteriaRepository = evaluationCriteriaRepository;
    this.priorityDecisionRoleCheck = priorityDecisionRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 評価基準を更新する。判定は権限（403）→ 評価基準があること（404）→ 入力の規則（400）の順で行い、権限のない操作者に評価基準が
   * あるかどうかを明かさない。同時の更新は version 列の楽観ロックで検出し、{@link OptimisticLockingFailureException} として伝えて
   * ハンドラが 409（w.ag.pr.2005）に変換する。
   *
   * @param command 更新内容
   * @return 更新した評価基準の ID
   * @throws PriorityDecisionPermissionDeniedException 操作者がプロダクトの PO でない場合（プロダクトが存在しない場合を含む）
   * @throws EntityNotFoundException プロダクトに評価基準が定義されていない場合
   * @throws IllegalArgumentException 変更理由が空白の場合・最大文字数を超える場合、または評価項目がドメインの規則に反する場合
   * @throws OptimisticLockingFailureException 同時の更新と競合した場合（version の競合と、同時の更新が同じ新しい評価項目を加えた
   *     ことによる一意制約違反）
   */
  public SnowflakeId execute(UpdateEvaluationCriteriaCommand command) {
    SnowflakeId productId = command.productId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    PriorityDecisionPermissions.requireProductOwner(
        priorityDecisionRoleCheck, productId, actorEmployeeId, "update evaluation criteria");
    EvaluationCriteria criteria =
        evaluationCriteriaRepository
            .findByProductId(productId)
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Evaluation criteria not found: product " + productId.value()));
    String reason = validateReason(command.reason());

    criteria.update(
        EvaluationCriterionItemInput.toItems(command.items(), snowflakeIdGenerator),
        LocalDateTime.now(clock));
    EvaluationCriteria saved = saveDetectingConcurrentUpdate(criteria);

    eventPublisher.publishEvent(
        new EvaluationCriteriaUpdated(
            saved.getId(), saved.getProductId(), actorEmployeeId, saved.getUpdatedAt(), reason));
    return saved.getId();
  }

  /**
   * 評価基準を保存し、その場で DB に反映する。同時の更新は version の競合（楽観ロックの失敗）として flush のときに検出し、
   * そのまま伝える。Hibernate は評価項目の INSERT を評価基準の version 付き UPDATE より先に実行するため、同じ version を読んだ 2 つの
   * 更新が同じ新しい組を加えると、version の検査より先に一意制約（uk_evaluation_criterion_items_category_name）に違反する。これも
   * 同時の更新として扱い、定義済み（409、w.ag.pr.2003）とは区別する。DB のメッセージは例外のメッセージに含めない。
   */
  private EvaluationCriteria saveDetectingConcurrentUpdate(EvaluationCriteria criteria) {
    try {
      return evaluationCriteriaRepository.saveAndFlush(criteria);
    } catch (DataIntegrityViolationException e) {
      throw new OptimisticLockingFailureException(
          "Evaluation criteria was updated by another request", e);
    }
  }

  /**
   * 変更理由を検証する（UC-PR-002 制約2、ADR-002）。リクエストの検証を通らない呼び出しでも記録の欠落を防ぐため、サービスでも確かめる。
   *
   * @throws IllegalArgumentException 空白だけの場合、または最大文字数を超える場合
   */
  private static String validateReason(String reason) {
    if (reason.isBlank()) {
      throw new IllegalArgumentException("Change reason is required");
    }
    if (reason.length() > EvaluationCriteria.CHANGE_REASON_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Change reason must be at most " + EvaluationCriteria.CHANGE_REASON_MAX_LENGTH + " characters");
    }
    return reason;
  }
}
