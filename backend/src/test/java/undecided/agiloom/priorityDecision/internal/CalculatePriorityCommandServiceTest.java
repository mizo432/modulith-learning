package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import undecided.agiloom.priorityDecision.spi.CostEstimate;
import undecided.agiloom.priorityDecision.spi.CostUnit;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.agiloom.priorityDecision.spi.KanoCategory;
import undecided.agiloom.priorityDecision.spi.KanoClassificationResult;
import undecided.agiloom.priorityDecision.spi.PriorityCalculated;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionBacklogItemQuery;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionScrumTeamQuery;
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.agiloom.priorityDecision.spi.PriorityScoreStatus;
import undecided.agiloom.priorityDecision.spi.RiskAssessment;
import undecided.agiloom.priorityDecision.spi.RiskLevel;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位計算コマンドサービスの単体テスト（UC-PR-008 優先順位を計算する）。
 *
 * <p>判定は docs/plans/issue-1023-plan.md D2 の順で、チームがあること（404）→ 操作者がチームの PO であること（403、関連アクター
 * ACT-02）→ プロダクトに評価基準があること（404、前置条件）→ 計算対象のすべての要求項目の評価がそろっていること（409、代替フロー
 * 3a）。評価がそろっているとは、価値スコア・Kano 分類結果・リスク評価結果・コスト見積りの 4 つがすべてあること（M4）。計算対象は
 * チームの DONE 以外の要求項目で、ポート（{@link PriorityDecisionBacklogItemQuery#findBacklogItemIdsToPrioritize}）が返す（M3・D4）。
 * 計算した結果を優先順位スコアに記録して保存し、保存した後のエンティティから要求項目ごとに EVT-PR-007（{@link PriorityCalculated}）を
 * 発行する（後置条件、D13）。拒否したときは何も保存せず、イベントも出さない。保存時の version の競合は
 * {@link PriorityCalculationConflictException} に変換する（D9）。リポジトリのテストダブルは、渡された要求項目 ID に属する行だけを
 * 返す（findByBacklogItemIdIn の意味と同じ）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("優先順位計算コマンドサービスの単体テスト（UC-PR-008）")
class CalculatePriorityCommandServiceTest {

  // チーム・プロダクト・操作者・評価者・評価基準・要求項目・スコアの取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId EVALUATOR_ID = SnowflakeId.of(8005L);
  private static final SnowflakeId CRITERIA_ID = SnowflakeId.of(9100L);
  private static final SnowflakeId ITEM_A = SnowflakeId.of(5001L);
  private static final SnowflakeId ITEM_B = SnowflakeId.of(5002L);
  private static final SnowflakeId ITEM_C = SnowflakeId.of(5003L);
  private static final LocalDateTime EVALUATED_AT = LocalDateTime.of(2026, 12, 18, 10, 0);

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");

  /** ナノ秒を含む時刻（マイクロ秒への切り捨てを確かめるため）。 */
  private static final LocalDateTime FIXED_TIME_WITH_NANOS =
      LocalDateTime.of(2026, 12, 20, 15, 45, 30, 123_456_789);

  private static final LocalDateTime FIXED_TIME =
      FIXED_TIME_WITH_NANOS.truncatedTo(ChronoUnit.MICROS);
  private static final Clock FIXED_CLOCK =
      Clock.fixed(FIXED_TIME_WITH_NANOS.atZone(ZONE).toInstant(), ZONE);

  @Mock private EvaluationCriteriaRepository evaluationCriteriaRepository;
  @Mock private PriorityScoreRepository priorityScoreRepository;
  @Mock private KanoClassificationResultRepository kanoClassificationResultRepository;
  @Mock private RiskAssessmentRepository riskAssessmentRepository;
  @Mock private CostEstimateRepository costEstimateRepository;
  @Mock private PriorityDecisionScrumTeamQuery scrumTeamQuery;
  @Mock private PriorityDecisionBacklogItemQuery backlogItemQuery;
  @Mock private PriorityDecisionRoleCheck priorityDecisionRoleCheck;
  @Mock private ApplicationEventPublisher eventPublisher;

  private CalculatePriorityCommandService service;

  /** リポジトリのテストダブルが返す行（要求項目 ID で絞り込んで返す）。 */
  private final List<PriorityScore> scores = new ArrayList<>();

  private final List<KanoClassificationResult> kanoResults = new ArrayList<>();
  private final List<RiskAssessment> riskAssessments = new ArrayList<>();
  private final List<CostEstimate> costEstimates = new ArrayList<>();
  private long nextId = 9500L;

  @BeforeEach
  void setUp() {
    service =
        new CalculatePriorityCommandService(
            evaluationCriteriaRepository,
            priorityScoreRepository,
            kanoClassificationResultRepository,
            riskAssessmentRepository,
            costEstimateRepository,
            scrumTeamQuery,
            backlogItemQuery,
            priorityDecisionRoleCheck,
            eventPublisher,
            FIXED_CLOCK);
  }

  private static CalculatePriorityCommand command() {
    return new CalculatePriorityCommand(SCRUM_TEAM_ID, ACTOR_ID);
  }

  /** 重みが価値40・Kano20・リスク20・コスト20の評価基準。 */
  private static EvaluationCriteria criteria() {
    return EvaluationCriteria.define(
        CRITERIA_ID,
        PRODUCT_ID,
        List.of(
            EvaluationCriterionItem.define(
                SnowflakeId.of(9201L), EvaluationCategory.VALUE, "顧客価値", new BigDecimal("40")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(9202L), EvaluationCategory.KANO, "Kano分類", new BigDecimal("20")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(9203L), EvaluationCategory.RISK, "技術リスク", new BigDecimal("20")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(9204L), EvaluationCategory.COST, "開発コスト", new BigDecimal("20"))),
        null,
        EVALUATOR_ID,
        EVALUATED_AT);
  }

  private SnowflakeId nextId() {
    return SnowflakeId.of(nextId++);
  }

  private PriorityScore givenValueScore(SnowflakeId backlogItemId, int valueScore) {
    PriorityScore score =
        PriorityScore.evaluate(nextId(), backlogItemId, valueScore, EVALUATOR_ID, EVALUATED_AT);
    scores.add(score);
    return score;
  }

  private void givenKano(SnowflakeId backlogItemId, KanoCategory category) {
    kanoResults.add(
        KanoClassificationResult.classify(
            nextId(), backlogItemId, category, EVALUATOR_ID, EVALUATED_AT));
  }

  private void givenRisk(SnowflakeId backlogItemId, RiskLevel level) {
    riskAssessments.add(
        RiskAssessment.evaluate(
            nextId(), backlogItemId, level, null, null, EVALUATOR_ID, EVALUATED_AT));
  }

  private void givenCost(SnowflakeId backlogItemId, int implementationCost) {
    costEstimates.add(
        CostEstimate.estimate(
            nextId(),
            backlogItemId,
            implementationCost,
            null,
            CostUnit.STORY_POINT,
            EVALUATOR_ID,
            EVALUATED_AT));
  }

  /** 4 つの評価がそろった要求項目。 */
  private PriorityScore givenFullyEvaluated(
      SnowflakeId backlogItemId, int valueScore, KanoCategory kano, RiskLevel risk, int cost) {
    PriorityScore score = givenValueScore(backlogItemId, valueScore);
    givenKano(backlogItemId, kano);
    givenRisk(backlogItemId, risk);
    givenCost(backlogItemId, cost);
    return score;
  }

  /** 計画 C4 の例：A は 100.00、B は 5.00 になる要求項目。 */
  private void givenPlannedExample() {
    givenFullyEvaluated(ITEM_A, 10, KanoCategory.MUST_BE, RiskLevel.LOW, 1);
    givenFullyEvaluated(ITEM_B, 1, KanoCategory.REVERSE, RiskLevel.HIGH, 4);
  }

  private void givenTeamOfProduct() {
    when(scrumTeamQuery.findProductId(SCRUM_TEAM_ID)).thenReturn(Optional.of(PRODUCT_ID));
  }

  private void givenActorIsProductOwnerOfTeam(boolean allowed) {
    when(priorityDecisionRoleCheck.isProductOwnerOfTeam(SCRUM_TEAM_ID, ACTOR_ID))
        .thenReturn(allowed);
  }

  private void givenCriteriaDefined() {
    when(evaluationCriteriaRepository.findByProductId(PRODUCT_ID))
        .thenReturn(Optional.of(criteria()));
  }

  private void givenTargets(SnowflakeId... backlogItemIds) {
    when(backlogItemQuery.findBacklogItemIdsToPrioritize(SCRUM_TEAM_ID))
        .thenReturn(List.of(backlogItemIds));
  }

  /** 4 つのリポジトリが、渡された要求項目 ID に属する行だけを返す状態にする。 */
  private void givenRepositoriesReturnRowsOfRequestedItems() {
    lenient()
        .when(priorityScoreRepository.findByBacklogItemIdIn(anyCollection()))
        .thenAnswer(i -> rowsOf(scores, i.getArgument(0), PriorityScore::getBacklogItemId));
    lenient()
        .when(kanoClassificationResultRepository.findByBacklogItemIdIn(anyCollection()))
        .thenAnswer(
            i -> rowsOf(kanoResults, i.getArgument(0), KanoClassificationResult::getBacklogItemId));
    lenient()
        .when(riskAssessmentRepository.findByBacklogItemIdIn(anyCollection()))
        .thenAnswer(i -> rowsOf(riskAssessments, i.getArgument(0), RiskAssessment::getBacklogItemId));
    lenient()
        .when(costEstimateRepository.findByBacklogItemIdIn(anyCollection()))
        .thenAnswer(i -> rowsOf(costEstimates, i.getArgument(0), CostEstimate::getBacklogItemId));
  }

  private static <T> List<T> rowsOf(
      List<T> rows, Collection<?> backlogItemIds, Function<T, SnowflakeId> backlogItemIdOf) {
    return rows.stream().filter(row -> backlogItemIds.contains(backlogItemIdOf.apply(row))).toList();
  }

  private void givenSaveReturnsArgument() {
    lenient()
        .when(priorityScoreRepository.saveAllAndFlush(anyIterable()))
        .thenAnswer(i -> listOf(i.<Iterable<PriorityScore>>getArgument(0)));
  }

  /** チームの PO が、評価基準が定義済みのプロダクトのチームで、指定した要求項目を計算できる状態にする。 */
  private void givenCalculable(SnowflakeId... targets) {
    givenTeamOfProduct();
    givenActorIsProductOwnerOfTeam(true);
    givenCriteriaDefined();
    givenTargets(targets);
    givenRepositoriesReturnRowsOfRequestedItems();
    givenSaveReturnsArgument();
  }

  private static List<PriorityScore> listOf(Iterable<PriorityScore> scores) {
    List<PriorityScore> list = new ArrayList<>();
    scores.forEach(list::add);
    return list;
  }

  @SuppressWarnings("unchecked")
  private List<PriorityScore> savedScores() {
    ArgumentCaptor<Iterable<PriorityScore>> captor = ArgumentCaptor.forClass(Iterable.class);
    verify(priorityScoreRepository).saveAllAndFlush(captor.capture());
    return listOf(captor.getValue());
  }

  private static Map<SnowflakeId, PriorityScore> byItem(List<PriorityScore> scores) {
    return scores.stream().collect(Collectors.toMap(PriorityScore::getBacklogItemId, s -> s));
  }

  private List<PriorityCalculated> publishedEvents() {
    ArgumentCaptor<PriorityCalculated> captor = ArgumentCaptor.forClass(PriorityCalculated.class);
    verify(eventPublisher, atLeast(0)).publishEvent(captor.capture());
    return captor.getAllValues();
  }

  private void assertNothingSavedOrPublished() {
    verify(priorityScoreRepository, never()).saveAllAndFlush(any());
    verify(priorityScoreRepository, never()).saveAll(any());
    verify(priorityScoreRepository, never()).saveAndFlush(any());
    verify(priorityScoreRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Nested
  @DisplayName("計算できる場合（基本フロー2〜5、後置条件）")
  class Success {

    @Test
    @DisplayName("計算したとき、対象の要求項目ごとに重みに基づくスコアと優先順位・計算者（操作者）・計算日時を記録して状態を未決定にし、すべてを保存する（C1・C4・C5・C6）")
    void shouldRecordCalculationToAllTargets() {
      givenPlannedExample();
      givenCalculable(ITEM_A, ITEM_B);

      service.execute(command());

      Map<SnowflakeId, PriorityScore> saved = byItem(savedScores());
      assertThat(saved).containsOnlyKeys(ITEM_A, ITEM_B);
      PriorityScore a = saved.get(ITEM_A);
      assertThat(a.getCalculatedScore()).isEqualByComparingTo("100.00");
      assertThat(a.getPriority()).isEqualTo(1);
      assertThat(a.getCalculatedBy()).isEqualTo(ACTOR_ID);
      assertThat(a.getCalculatedAt()).isEqualTo(FIXED_TIME);
      assertThat(a.getStatus()).isEqualTo(PriorityScoreStatus.UNDECIDED);
      PriorityScore b = saved.get(ITEM_B);
      assertThat(b.getCalculatedScore()).isEqualByComparingTo("5.00");
      assertThat(b.getPriority()).isEqualTo(2);
      assertThat(b.getCalculatedBy()).isEqualTo(ACTOR_ID);
      assertThat(b.getCalculatedAt()).isEqualTo(FIXED_TIME);
      assertThat(b.getStatus()).isEqualTo(PriorityScoreStatus.UNDECIDED);
    }

    @Test
    @DisplayName("計算しても、価値スコア・評価者・評価日時は変えない（評価の記録を上書きしない）")
    void shouldKeepEvaluation() {
      givenPlannedExample();
      givenCalculable(ITEM_A, ITEM_B);

      service.execute(command());

      PriorityScore a = byItem(savedScores()).get(ITEM_A);
      assertThat(a.getValueScore()).isEqualTo(10);
      assertThat(a.getEvaluatedBy()).isEqualTo(EVALUATOR_ID);
      assertThat(a.getEvaluatedAt()).isEqualTo(EVALUATED_AT);
    }

    @Test
    @DisplayName("Clockの時刻がナノ秒を含むとき、記録する計算日時と結果の計算日時はマイクロ秒に切り捨てた値になる（#1287）")
    void shouldTruncateCalculatedAtToMicros() {
      givenPlannedExample();
      givenCalculable(ITEM_A, ITEM_B);

      PriorityCalculationResult result = service.execute(command());

      assertThat(result.calculatedAt()).isEqualTo(FIXED_TIME).isNotEqualTo(FIXED_TIME_WITH_NANOS);
      assertThat(savedScores())
          .extracting(PriorityScore::getCalculatedAt)
          .containsOnly(FIXED_TIME);
    }

    @Test
    @DisplayName("計算したとき、結果はチームID・評価基準ID・計算者・計算日時と、保存した優先順位スコア（saveAllAndFlushの戻り値）を持つ（基本フロー4、D15）")
    void shouldReturnSavedScores() {
      givenPlannedExample();
      givenCalculable(ITEM_A, ITEM_B);

      PriorityCalculationResult result = service.execute(command());

      assertThat(result.scrumTeamId()).isEqualTo(SCRUM_TEAM_ID);
      assertThat(result.evaluationCriteriaId()).isEqualTo(CRITERIA_ID);
      assertThat(result.calculatedBy()).isEqualTo(ACTOR_ID);
      assertThat(result.calculatedAt()).isEqualTo(FIXED_TIME);
      assertThat(result.priorityScores())
          .extracting(PriorityScore::getBacklogItemId)
          .containsExactlyInAnyOrder(ITEM_A, ITEM_B);
    }

    @Test
    @DisplayName("未決定のスコアを計算し直したとき、拒否せず新しい計算結果で保存する（再計算を許す、M5）")
    void shouldAllowRecalculation() {
      givenPlannedExample();
      scores.forEach(
          score ->
              score.calculate(new BigDecimal("50.00"), 9, EVALUATOR_ID, EVALUATED_AT));
      givenCalculable(ITEM_A, ITEM_B);

      service.execute(command());

      PriorityScore a = byItem(savedScores()).get(ITEM_A);
      assertThat(a.getCalculatedScore()).isEqualByComparingTo("100.00");
      assertThat(a.getPriority()).isEqualTo(1);
      assertThat(a.getCalculatedBy()).isEqualTo(ACTOR_ID);
      assertThat(a.getStatus()).isEqualTo(PriorityScoreStatus.UNDECIDED);
    }

    @Test
    @DisplayName("権限はチームIDと操作者で、チームのPOであるかだけで判定する（ACT-02。POまたは開発者の判定やプロダクト単位の判定を使わない）")
    void shouldCheckProductOwnerOfTeamOnly() {
      givenPlannedExample();
      givenCalculable(ITEM_A, ITEM_B);

      service.execute(command());

      verify(priorityDecisionRoleCheck).isProductOwnerOfTeam(SCRUM_TEAM_ID, ACTOR_ID);
      verifyNoMoreInteractions(priorityDecisionRoleCheck);
    }

    @Test
    @DisplayName("ポートが返したチームの計算対象の要求項目だけを計算する（他の要求項目の行は計算も保存もしない、M3・C13）")
    void shouldCalculateOnlyTargetsOfTeam() {
      givenPlannedExample();
      // ITEM_C は評価がそろっているが、ポートが計算対象として返さない（DONE・他チームなど）
      PriorityScore other = givenFullyEvaluated(ITEM_C, 5, KanoCategory.ATTRACTIVE, RiskLevel.MEDIUM, 2);
      givenCalculable(ITEM_A, ITEM_B);

      service.execute(command());

      assertThat(byItem(savedScores())).doesNotContainKey(ITEM_C);
      assertThat(other.getCalculatedScore()).isNull();
      assertThat(publishedEvents())
          .extracting(PriorityCalculated::backlogItemId)
          .doesNotContain(ITEM_C);
    }
  }

  @Nested
  @DisplayName("EVT-PR-007（PriorityCalculated）の発行（後置条件、D13）")
  class Event {

    @Test
    @DisplayName("計算したとき、保存の後に要求項目ごとにPriorityCalculatedを1件ずつ発行する")
    void shouldPublishOnePerItemAfterSave() {
      givenPlannedExample();
      givenCalculable(ITEM_A, ITEM_B);

      service.execute(command());

      InOrder order = inOrder(priorityScoreRepository, eventPublisher);
      order.verify(priorityScoreRepository).saveAllAndFlush(anyIterable());
      order.verify(eventPublisher, times(2)).publishEvent(any(PriorityCalculated.class));
      verify(eventPublisher, times(2)).publishEvent(any(Object.class));
      assertThat(publishedEvents())
          .extracting(PriorityCalculated::backlogItemId)
          .containsExactlyInAnyOrder(ITEM_A, ITEM_B);
    }

    @Test
    @DisplayName("PriorityCalculatedは、スコアID・要求項目ID・優先順位・計算者（操作者）・計算日時（切り捨てたClockの時刻）を持つ（EVT-PR-007、M6）")
    void shouldPublishEventValues() {
      givenPlannedExample();
      givenCalculable(ITEM_A, ITEM_B);

      service.execute(command());

      Map<SnowflakeId, PriorityScore> saved = byItem(savedScores());
      Map<SnowflakeId, PriorityCalculated> events =
          publishedEvents().stream()
              .collect(Collectors.toMap(PriorityCalculated::backlogItemId, e -> e));
      PriorityCalculated a = events.get(ITEM_A);
      assertThat(a.scoreId()).isEqualTo(saved.get(ITEM_A).getId());
      assertThat(a.priority()).isEqualTo(1);
      assertThat(a.calculatedBy()).isEqualTo(ACTOR_ID);
      assertThat(a.calculatedAt()).isEqualTo(FIXED_TIME);
      PriorityCalculated b = events.get(ITEM_B);
      assertThat(b.scoreId()).isEqualTo(saved.get(ITEM_B).getId());
      assertThat(b.priority()).isEqualTo(2);
    }

    @Test
    @DisplayName("イベントは保存した後のエンティティ（saveAllAndFlushの戻り値）の値から作る")
    void shouldPublishFromSavedEntities() {
      givenPlannedExample();
      givenCalculable(ITEM_A, ITEM_B);
      PriorityScore persisted =
          PriorityScore.evaluate(SnowflakeId.of(9999L), ITEM_A, 3, EVALUATOR_ID, EVALUATED_AT);
      persisted.calculate(new BigDecimal("12.34"), 7, EVALUATOR_ID, EVALUATED_AT);
      when(priorityScoreRepository.saveAllAndFlush(anyIterable())).thenReturn(List.of(persisted));

      PriorityCalculationResult result = service.execute(command());

      assertThat(result.priorityScores()).containsExactly(persisted);
      List<PriorityCalculated> events = publishedEvents();
      assertThat(events).hasSize(1);
      assertThat(events.get(0).scoreId()).isEqualTo(SnowflakeId.of(9999L));
      assertThat(events.get(0).priority()).isEqualTo(7);
      assertThat(events.get(0).calculatedBy()).isEqualTo(EVALUATOR_ID);
      assertThat(events.get(0).calculatedAt()).isEqualTo(EVALUATED_AT);
    }

    @Test
    @DisplayName("計算対象の要求項目がないとき、空の結果を返し、イベントを発行しない（D14）")
    void shouldReturnEmptyWithoutEventWhenNoTargets() {
      givenCalculable();

      PriorityCalculationResult result = service.execute(command());

      assertThat(result.priorityScores()).isEmpty();
      assertThat(result.evaluationCriteriaId()).isEqualTo(CRITERIA_ID);
      verifyNoInteractions(eventPublisher);
    }
  }

  @Nested
  @DisplayName("評価が未完了の項目がある場合（代替フロー3a、C7）")
  class Unevaluated {

    @Test
    @DisplayName("評価が足りない要求項目があるとき、UnevaluatedBacklogItemsExceptionとなり、足りない要求項目と欠けているカテゴリ（カテゴリの定義順）を返し、評価がそろった項目を含めない")
    void shouldListUnevaluatedItems() {
      givenFullyEvaluated(ITEM_A, 10, KanoCategory.MUST_BE, RiskLevel.LOW, 1);
      // B は価値とリスクだけ、C は価値スコアがなく Kano・リスク・コストだけ
      givenValueScore(ITEM_B, 5);
      givenRisk(ITEM_B, RiskLevel.MEDIUM);
      givenKano(ITEM_C, KanoCategory.ATTRACTIVE);
      givenRisk(ITEM_C, RiskLevel.LOW);
      givenCost(ITEM_C, 3);
      givenCalculable(ITEM_A, ITEM_B, ITEM_C);

      assertThatThrownBy(() -> service.execute(command()))
          .isInstanceOfSatisfying(
              UnevaluatedBacklogItemsException.class,
              e -> {
                Map<SnowflakeId, List<EvaluationCategory>> missing =
                    e.getUnevaluatedItems().stream()
                        .collect(
                            Collectors.toMap(
                                UnevaluatedBacklogItem::backlogItemId,
                                UnevaluatedBacklogItem::missingCategories));
                assertThat(missing).containsOnlyKeys(ITEM_B, ITEM_C);
                assertThat(missing.get(ITEM_B))
                    .containsExactly(EvaluationCategory.KANO, EvaluationCategory.COST);
                assertThat(missing.get(ITEM_C)).containsExactly(EvaluationCategory.VALUE);
              });
    }

    @Test
    @DisplayName("評価が足りない要求項目があるとき、評価がそろった項目も含めて何も計算・保存せず、イベントも発行しない（一部だけ計算しない）")
    void shouldNotCalculatePartially() {
      PriorityScore a = givenFullyEvaluated(ITEM_A, 10, KanoCategory.MUST_BE, RiskLevel.LOW, 1);
      givenValueScore(ITEM_B, 5);
      givenCalculable(ITEM_A, ITEM_B);

      assertThatThrownBy(() -> service.execute(command()))
          .isInstanceOf(UnevaluatedBacklogItemsException.class);

      assertThat(a.getCalculatedScore()).isNull();
      assertThat(a.getStatus()).isEqualTo(PriorityScoreStatus.EVALUATING);
      assertNothingSavedOrPublished();
    }

    @Test
    @DisplayName("どの評価もない要求項目は、4つのカテゴリすべてが欠けている項目として返す")
    void shouldListItemWithNoEvaluation() {
      givenCalculable(ITEM_A);

      assertThatThrownBy(() -> service.execute(command()))
          .isInstanceOfSatisfying(
              UnevaluatedBacklogItemsException.class,
              e -> {
                assertThat(e.getUnevaluatedItems()).hasSize(1);
                assertThat(e.getUnevaluatedItems().get(0).backlogItemId()).isEqualTo(ITEM_A);
                assertThat(e.getUnevaluatedItems().get(0).missingCategories())
                    .containsExactly(
                        EvaluationCategory.VALUE,
                        EvaluationCategory.KANO,
                        EvaluationCategory.RISK,
                        EvaluationCategory.COST);
              });
      assertNothingSavedOrPublished();
    }
  }

  @Nested
  @DisplayName("前置条件と権限（400以外の拒否、D2: 404 → 403 → 404）")
  class PreconditionAndPermission {

    @Test
    @DisplayName("チームが存在しないとき、EntityNotFoundException（404）となり、メッセージにチームIDを含め、権限の判定・評価基準の照会・保存・発行をしない（C9）")
    void shouldRejectMissingTeam() {
      when(scrumTeamQuery.findProductId(SCRUM_TEAM_ID)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> service.execute(command()))
          .isInstanceOf(EntityNotFoundException.class)
          .hasMessageContaining(String.valueOf(SCRUM_TEAM_ID.value()));
      verifyNoInteractions(priorityDecisionRoleCheck, evaluationCriteriaRepository);
      assertNothingSavedOrPublished();
    }

    @Test
    @DisplayName("操作者がチームのPOでない（SM・開発者・チーム外・別チームのPO）とき、PriorityDecisionPermissionDeniedException（403）となり、メッセージにチームを含め、評価基準を照会せず、保存・発行をしない（ACT-02、C2）")
    void shouldRejectNonProductOwner() {
      givenTeamOfProduct();
      givenActorIsProductOwnerOfTeam(false);

      assertThatThrownBy(() -> service.execute(command()))
          .isInstanceOf(PriorityDecisionPermissionDeniedException.class)
          .hasMessageContaining("team " + SCRUM_TEAM_ID.value());
      verifyNoInteractions(evaluationCriteriaRepository);
      assertNothingSavedOrPublished();
    }

    @Test
    @DisplayName("プロダクトに評価基準が定義されていないとき、EntityNotFoundException（404）となり、メッセージは既存の評価基準なしと同じ書式で、既定の重みで計算せず、保存・発行をしない（前置条件、C3）")
    void shouldRejectMissingCriteria() {
      givenTeamOfProduct();
      givenActorIsProductOwnerOfTeam(true);
      when(evaluationCriteriaRepository.findByProductId(PRODUCT_ID)).thenReturn(Optional.empty());
      lenient().when(backlogItemQuery.findBacklogItemIdsToPrioritize(SCRUM_TEAM_ID))
          .thenReturn(List.of(ITEM_A));
      givenFullyEvaluated(ITEM_A, 10, KanoCategory.MUST_BE, RiskLevel.LOW, 1);
      givenRepositoriesReturnRowsOfRequestedItems();

      assertThatThrownBy(() -> service.execute(command()))
          .isInstanceOf(EntityNotFoundException.class)
          .hasMessage("Evaluation criteria not found: product " + PRODUCT_ID.value());
      assertNothingSavedOrPublished();
    }

    @Test
    @DisplayName("評価基準がなく評価も足りないとき、3a（409）ではなく評価基準なし（404）を返す（前置条件の判定が先、D2）")
    void shouldCheckCriteriaBeforeUnevaluated() {
      givenTeamOfProduct();
      givenActorIsProductOwnerOfTeam(true);
      when(evaluationCriteriaRepository.findByProductId(PRODUCT_ID)).thenReturn(Optional.empty());
      lenient().when(backlogItemQuery.findBacklogItemIdsToPrioritize(SCRUM_TEAM_ID))
          .thenReturn(List.of(ITEM_A));
      givenRepositoriesReturnRowsOfRequestedItems();

      assertThatThrownBy(() -> service.execute(command()))
          .isInstanceOf(EntityNotFoundException.class);
    }
  }

  @Nested
  @DisplayName("同時の更新（409、C10）")
  class Concurrency {

    @Test
    @DisplayName("保存時にversionの競合（OptimisticLockingFailureException）が起きたとき、PriorityCalculationConflictExceptionに変換し、ORMのメッセージや他の操作の文言を含めず、イベントを発行しない（D9）")
    void shouldConvertOptimisticLockFailure() {
      givenPlannedExample();
      givenCalculable(ITEM_A, ITEM_B);
      when(priorityScoreRepository.saveAllAndFlush(anyIterable()))
          .thenThrow(
              new OptimisticLockingFailureException(
                  "Row was updated or deleted by another transaction: secret_detail"));

      assertThatThrownBy(() -> service.execute(command()))
          .isInstanceOf(PriorityCalculationConflictException.class)
          .satisfies(
              e ->
                  assertThat(e.getMessage())
                      .doesNotContainIgnoringCase("secret_detail")
                      .doesNotContainIgnoringCase("another transaction")
                      .doesNotContainIgnoringCase("evaluation criteria")
                      .doesNotContainIgnoringCase("value score")
                      .doesNotContainIgnoringCase("kano")
                      .doesNotContainIgnoringCase("cost"));
      verifyNoInteractions(eventPublisher);
    }
  }
}
