package undecided.agiloom.priorityDecision.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.priorityDecision.spi.CostEstimate;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.KanoClassificationResult;
import undecided.agiloom.priorityDecision.spi.PriorityCalculated;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionBacklogItemQuery;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionScrumTeamQuery;
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.agiloom.priorityDecision.spi.RiskAssessment;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位計算コマンドサービス（UC-PR-008 優先順位を計算する）。
 *
 * <p>スクラムチームの DONE 以外の要求項目について、プロダクトの評価基準の重みに基づいて優先順位スコアと優先順位を計算し、優先順位
 * スコア（INF-PR-02）に記録して、要求項目ごとに EVT-PR-007（{@link PriorityCalculated}）を発行する。計算できるのはチームの PO
 * だけ（関連アクター ACT-02）。評価基準が定義されていることと、計算対象のすべての要求項目の評価（価値・Kano・リスク・コスト）が
 * そろっていることが前置条件（docs/plans/issue-1023-plan.md M3・M4）。
 */
@Service
@Transactional
class CalculatePriorityCommandService {

  private static final String OPERATION = "calculate priority";

  private static final String CONFLICT_MESSAGE = "Priority scores were updated by another request";

  private final EvaluationCriteriaRepository evaluationCriteriaRepository;
  private final PriorityScoreRepository priorityScoreRepository;
  private final KanoClassificationResultRepository kanoClassificationResultRepository;
  private final RiskAssessmentRepository riskAssessmentRepository;
  private final CostEstimateRepository costEstimateRepository;
  private final PriorityDecisionScrumTeamQuery scrumTeamQuery;
  private final PriorityDecisionBacklogItemQuery backlogItemQuery;
  private final PriorityDecisionRoleCheck priorityDecisionRoleCheck;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  CalculatePriorityCommandService(
      EvaluationCriteriaRepository evaluationCriteriaRepository,
      PriorityScoreRepository priorityScoreRepository,
      KanoClassificationResultRepository kanoClassificationResultRepository,
      RiskAssessmentRepository riskAssessmentRepository,
      CostEstimateRepository costEstimateRepository,
      PriorityDecisionScrumTeamQuery scrumTeamQuery,
      PriorityDecisionBacklogItemQuery backlogItemQuery,
      PriorityDecisionRoleCheck priorityDecisionRoleCheck,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.evaluationCriteriaRepository = evaluationCriteriaRepository;
    this.priorityScoreRepository = priorityScoreRepository;
    this.kanoClassificationResultRepository = kanoClassificationResultRepository;
    this.riskAssessmentRepository = riskAssessmentRepository;
    this.costEstimateRepository = costEstimateRepository;
    this.scrumTeamQuery = scrumTeamQuery;
    this.backlogItemQuery = backlogItemQuery;
    this.priorityDecisionRoleCheck = priorityDecisionRoleCheck;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * チームの要求項目の優先順位を計算する。判定はチームがあること（404）→ 操作者がチームの PO であること（403）→ プロダクトに評価基準が
   * あること（404）→ 計算対象のすべての要求項目の評価がそろっていること（409、代替フロー3a）の順で行い（docs/plans/issue-1023-plan.md
   * D2）、拒否したときは何も書き換えない。計算対象がなければ空の結果を返し、イベントは発行しない（D14）。イベントは保存した優先順位
   * スコアの値から作る（D13）。
   *
   * @param command 計算の内容
   * @return 計算結果
   * @throws EntityNotFoundException チームが存在しない場合、またはプロダクトに評価基準が定義されていない場合
   * @throws PriorityDecisionPermissionDeniedException 操作者がチームの PO でない場合
   * @throws UnevaluatedBacklogItemsException 評価が未完了の要求項目がある場合
   * @throws PriorityCalculationConflictException 保存が同時の更新と競合した場合
   */
  public PriorityCalculationResult execute(CalculatePriorityCommand command) {
    SnowflakeId scrumTeamId = command.scrumTeamId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    SnowflakeId productId =
        scrumTeamQuery
            .findProductId(scrumTeamId)
            .orElseThrow(() -> NotFoundExceptions.scrumTeamOf(scrumTeamId));
    PriorityDecisionPermissions.requireProductOwnerOfTeam(
        priorityDecisionRoleCheck, scrumTeamId, actorEmployeeId, OPERATION);
    EvaluationCriteria criteria =
        evaluationCriteriaRepository
            .findByProductId(productId)
            .orElseThrow(() -> NotFoundExceptions.evaluationCriteriaOf(productId));

    LocalDateTime calculatedAt = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    List<SnowflakeId> targets = backlogItemQuery.findBacklogItemIdsToPrioritize(scrumTeamId);
    if (targets.isEmpty()) {
      return new PriorityCalculationResult(
          scrumTeamId, criteria.getId(), actorEmployeeId, calculatedAt, List.of());
    }

    Evaluations evaluations = loadEvaluations(targets);
    List<UnevaluatedBacklogItem> unevaluated = evaluations.unevaluatedItems(targets);
    if (!unevaluated.isEmpty()) {
      throw new UnevaluatedBacklogItemsException(unevaluated);
    }

    List<PriorityScore> calculated = new ArrayList<>();
    for (CalculatedPriority result :
        PriorityCalculator.calculate(criteria, evaluations.calculationInputs(targets))) {
      PriorityScore score = evaluations.scoreOf(result.backlogItemId());
      score.calculate(result.score(), result.priority(), actorEmployeeId, calculatedAt);
      calculated.add(score);
    }
    List<PriorityScore> saved = saveDetectingConcurrentUpdate(calculated);

    saved.forEach(score -> eventPublisher.publishEvent(priorityCalculatedOf(score)));
    return new PriorityCalculationResult(
        scrumTeamId, criteria.getId(), actorEmployeeId, calculatedAt, saved);
  }

  /** 計算対象の要求項目の 4 つの評価を、評価ごとに 1 回の照会でまとめて読む（要求項目ごとに照会しない）。 */
  private Evaluations loadEvaluations(List<SnowflakeId> targets) {
    return new Evaluations(
        byBacklogItemId(
            priorityScoreRepository.findByBacklogItemIdIn(targets), PriorityScore::getBacklogItemId),
        byBacklogItemId(
            kanoClassificationResultRepository.findByBacklogItemIdIn(targets),
            KanoClassificationResult::getBacklogItemId),
        byBacklogItemId(
            riskAssessmentRepository.findByBacklogItemIdIn(targets),
            RiskAssessment::getBacklogItemId),
        byBacklogItemId(
            costEstimateRepository.findByBacklogItemIdIn(targets), CostEstimate::getBacklogItemId));
  }

  private static <T> Map<SnowflakeId, T> byBacklogItemId(
      List<T> rows, Function<T, SnowflakeId> backlogItemIdOf) {
    return rows.stream().collect(Collectors.toMap(backlogItemIdOf, Function.identity()));
  }

  /**
   * 優先順位スコアをまとめて保存し、その場で DB に反映する。計算の間にほかの操作（価値の評価し直し、別の計算）が同じ優先順位スコアを
   * 更新すると version の競合（楽観ロックの失敗）になる。これを {@link PriorityCalculationConflictException} に変換し、ほかの操作の
   * 競合（2003・2005〜2009）と区別する。ORM のメッセージは例外のメッセージに含めない。
   */
  private List<PriorityScore> saveDetectingConcurrentUpdate(List<PriorityScore> scores) {
    try {
      return priorityScoreRepository.saveAllAndFlush(scores);
    } catch (OptimisticLockingFailureException e) {
      throw new PriorityCalculationConflictException(CONFLICT_MESSAGE, e);
    }
  }

  /** 保存した優先順位スコアから EVT-PR-007 を作る。計算結果を記録した後のため、計算の 4 つの値は必ずある。 */
  private static PriorityCalculated priorityCalculatedOf(PriorityScore score) {
    return new PriorityCalculated(
        score.getId(),
        score.getBacklogItemId(),
        Objects.requireNonNull(score.getPriority()),
        Objects.requireNonNull(score.getCalculatedBy()),
        Objects.requireNonNull(score.getCalculatedAt()));
  }

  /** 計算対象の要求項目の、価値スコア・Kano 分類結果・リスク評価結果・コスト見積り（要求項目の ID ごと）。 */
  private record Evaluations(
      Map<SnowflakeId, PriorityScore> scores,
      Map<SnowflakeId, KanoClassificationResult> kanoResults,
      Map<SnowflakeId, RiskAssessment> riskAssessments,
      Map<SnowflakeId, CostEstimate> costEstimates) {

    /** 評価が足りない要求項目を、対象の順に、欠けているカテゴリ（{@link EvaluationCategory} の定義順）とともに返す（M4）。 */
    List<UnevaluatedBacklogItem> unevaluatedItems(List<SnowflakeId> targets) {
      List<UnevaluatedBacklogItem> unevaluated = new ArrayList<>();
      for (SnowflakeId backlogItemId : targets) {
        List<EvaluationCategory> missing = new ArrayList<>();
        for (EvaluationCategory category : EvaluationCategory.values()) {
          if (!isEvaluated(category, backlogItemId)) {
            missing.add(category);
          }
        }
        if (!missing.isEmpty()) {
          unevaluated.add(new UnevaluatedBacklogItem(backlogItemId, List.copyOf(missing)));
        }
      }
      return unevaluated;
    }

    private boolean isEvaluated(EvaluationCategory category, SnowflakeId backlogItemId) {
      return switch (category) {
        case VALUE -> scores.containsKey(backlogItemId);
        case KANO -> kanoResults.containsKey(backlogItemId);
        case RISK -> riskAssessments.containsKey(backlogItemId);
        case COST -> costEstimates.containsKey(backlogItemId);
      };
    }

    /** 計算の入力を作る。{@link #unevaluatedItems} が空であること（4 つの評価がそろっていること）を確かめた後に呼ぶ。 */
    List<PriorityCalculationInput> calculationInputs(List<SnowflakeId> targets) {
      return targets.stream()
          .map(
              backlogItemId -> {
                CostEstimate cost = Objects.requireNonNull(costEstimates.get(backlogItemId));
                return new PriorityCalculationInput(
                    backlogItemId,
                    scoreOf(backlogItemId).getValueScore(),
                    Objects.requireNonNull(kanoResults.get(backlogItemId)).getKanoCategory(),
                    Objects.requireNonNull(riskAssessments.get(backlogItemId)).getRiskLevel(),
                    cost.getImplementationCost(),
                    cost.getCostUnit());
              })
          .toList();
    }

    PriorityScore scoreOf(SnowflakeId backlogItemId) {
      return Objects.requireNonNull(scores.get(backlogItemId));
    }
  }
}
