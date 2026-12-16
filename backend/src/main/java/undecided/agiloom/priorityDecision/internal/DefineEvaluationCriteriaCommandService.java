package undecided.agiloom.priorityDecision.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteriaDefined;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 評価基準定義コマンドサービス（UC-PR-001 評価基準を定義する）。
 *
 * <p>プロダクトに評価基準（INF-PR-01）を定義済みで登録し、EVT-PR-001（{@link EvaluationCriteriaDefined}）を発行する。定義できるのは
 * プロダクトのいずれかのチームの PO のみ（関連アクター ACT-02）で、プロダクトごとに 1 つだけ定義できる（前置条件「評価基準が未定義で
 * あること」）。
 */
@Service
@Transactional
class DefineEvaluationCriteriaCommandService {

  private final EvaluationCriteriaRepository evaluationCriteriaRepository;
  private final PriorityDecisionRoleCheck priorityDecisionRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  DefineEvaluationCriteriaCommandService(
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
   * 評価基準を定義する。判定は権限（403）→ 未定義であること（409）→ 入力の規則（400）の順で行い、権限のない操作者に定義済みか
   * どうかを明かさない。
   *
   * @param command 定義内容
   * @return 登録した評価基準の ID
   * @throws PriorityDecisionPermissionDeniedException 操作者がプロダクトの PO でない場合（プロダクトが存在しない場合を含む）
   * @throws IllegalStateException プロダクトに評価基準がすでに定義されている場合（同時の定義による一意制約違反を含む）
   * @throws IllegalArgumentException 入力がドメインの規則に反する場合（必須カテゴリの不足、重みの合計、重複、空白、最大文字数、
   *     重みの範囲・桁数）
   */
  public SnowflakeId execute(DefineEvaluationCriteriaCommand command) {
    SnowflakeId productId = command.productId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    PriorityDecisionPermissions.requireProductOwner(
        priorityDecisionRoleCheck, productId, actorEmployeeId, "define evaluation criteria");
    if (evaluationCriteriaRepository.existsByProductId(productId)) {
      throw alreadyDefined(productId, null);
    }

    EvaluationCriteria saved =
        saveDetectingConcurrentDefinition(
            EvaluationCriteria.define(
                snowflakeIdGenerator.nextIdValue(),
                productId,
                itemsOf(command.items()),
                command.remarks(),
                actorEmployeeId,
                LocalDateTime.now(clock)));

    eventPublisher.publishEvent(
        new EvaluationCriteriaDefined(
            saved.getId(), saved.getProductId(), saved.getCreatedBy(), saved.getCreatedAt()));
    return saved.getId();
  }

  /** 入力の評価項目を、それぞれ Snowflake ID を採番して入力の順に評価項目にする。 */
  private List<EvaluationCriterionItem> itemsOf(List<DefineEvaluationCriteriaCommand.Item> items) {
    return items.stream()
        .map(
            item ->
                EvaluationCriterionItem.define(
                    snowflakeIdGenerator.nextIdValue(), item.category(), item.name(), item.weight()))
        .toList();
  }

  /**
   * 評価基準を保存し、その場で DB に反映する。同じプロダクトへの同時の定義は一意制約（uk_evaluation_criteria_product）の違反として
   * flush のときに検出し、未定義であることの違反（409）に変換する。DB のメッセージは応答に含めない。
   */
  private EvaluationCriteria saveDetectingConcurrentDefinition(EvaluationCriteria criteria) {
    try {
      return evaluationCriteriaRepository.saveAndFlush(criteria);
    } catch (DataIntegrityViolationException e) {
      throw alreadyDefined(criteria.getProductId(), e);
    }
  }

  private static IllegalStateException alreadyDefined(
      SnowflakeId productId, @Nullable Throwable cause) {
    return new IllegalStateException(
        "Evaluation criteria already defined: product " + productId.value(), cause);
  }
}
