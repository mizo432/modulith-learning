package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteriaDefined;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteriaStatus;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 評価基準定義コマンドサービスの単体テスト（UC-PR-001 評価基準を定義する）。
 *
 * <p>判定は権限（403、PO のみ、ACT-02）→ 未定義であること（409、前置条件）→ 入力の検証（400）の順。保存の後に EVT-PR-001
 * （{@link EvaluationCriteriaDefined}）を 1 回だけ発行し、拒否したときは保存も発行もしない。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("評価基準定義コマンドサービスの単体テスト（UC-PR-001）")
class DefineEvaluationCriteriaCommandServiceTest {

  // プロダクト ID・操作者・評価基準 ID・項目 ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId ID_1 = SnowflakeId.of(9101L);
  private static final SnowflakeId ID_2 = SnowflakeId.of(9102L);
  private static final SnowflakeId ID_3 = SnowflakeId.of(9103L);
  private static final SnowflakeId ID_4 = SnowflakeId.of(9104L);
  private static final SnowflakeId ID_5 = SnowflakeId.of(9105L);
  private static final String REMARKS = "四半期ごとに見直す";

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 16, 10, 30);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private EvaluationCriteriaRepository evaluationCriteriaRepository;
  @Mock private PriorityDecisionRoleCheck priorityDecisionRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private DefineEvaluationCriteriaCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new DefineEvaluationCriteriaCommandService(
            evaluationCriteriaRepository,
            priorityDecisionRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private static DefineEvaluationCriteriaCommand.Item item(
      EvaluationCategory category, String name, String weight) {
    return new DefineEvaluationCriteriaCommand.Item(category, name, new BigDecimal(weight));
  }

  /** 4 カテゴリを 1 項目ずつ含み、重みの合計が 100 の項目（40 + 20 + 25 + 15）。 */
  private static List<DefineEvaluationCriteriaCommand.Item> validItems() {
    return List.of(
        item(EvaluationCategory.VALUE, "顧客価値", "40"),
        item(EvaluationCategory.KANO, "Kano分類", "20"),
        item(EvaluationCategory.RISK, "技術リスク", "25"),
        item(EvaluationCategory.COST, "開発コスト", "15"));
  }

  private static DefineEvaluationCriteriaCommand command(
      List<DefineEvaluationCriteriaCommand.Item> items, @Nullable String remarks) {
    return new DefineEvaluationCriteriaCommand(PRODUCT_ID, items, remarks, ACTOR_ID);
  }

  private static DefineEvaluationCriteriaCommand command() {
    return command(validItems(), REMARKS);
  }

  private void givenActorIsProductOwner(boolean productOwner) {
    when(priorityDecisionRoleCheck.isProductOwner(PRODUCT_ID, ACTOR_ID)).thenReturn(productOwner);
  }

  private void givenAlreadyDefined(boolean defined) {
    when(evaluationCriteriaRepository.existsByProductId(PRODUCT_ID)).thenReturn(defined);
  }

  private void givenIdsIssued() {
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(ID_1, ID_2, ID_3, ID_4, ID_5);
  }

  private void givenDefinable() {
    givenActorIsProductOwner(true);
    givenAlreadyDefined(false);
    givenIdsIssued();
    when(evaluationCriteriaRepository.saveAndFlush(any(EvaluationCriteria.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  private EvaluationCriteria savedCriteria() {
    ArgumentCaptor<EvaluationCriteria> captor = ArgumentCaptor.forClass(EvaluationCriteria.class);
    verify(evaluationCriteriaRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private EvaluationCriteriaDefined publishedEvent() {
    ArgumentCaptor<EvaluationCriteriaDefined> captor =
        ArgumentCaptor.forClass(EvaluationCriteriaDefined.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(evaluationCriteriaRepository, never()).saveAndFlush(any());
    verify(evaluationCriteriaRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("POが定義したとき、入力の評価項目・備考・プロダクトID・操作者を定義者・Clockの時刻で定義済みとして保存し、評価基準のIDを返す（基本フロー3〜6）")
  void shouldSaveDefinedCriteria() {
    givenDefinable();

    SnowflakeId id = service.execute(command());

    EvaluationCriteria saved = savedCriteria();
    assertThat(id).isEqualTo(saved.getId());
    assertThat(saved.getProductId()).isEqualTo(PRODUCT_ID);
    assertThat(saved.getStatus()).isEqualTo(EvaluationCriteriaStatus.DEFINED);
    assertThat(saved.getRemarks()).isEqualTo(REMARKS);
    assertThat(saved.getCreatedBy()).isEqualTo(ACTOR_ID);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getItems())
        .extracting(EvaluationCriterionItem::getCategory, EvaluationCriterionItem::getName)
        .containsExactly(
            tuple(EvaluationCategory.VALUE, "顧客価値"),
            tuple(EvaluationCategory.KANO, "Kano分類"),
            tuple(EvaluationCategory.RISK, "技術リスク"),
            tuple(EvaluationCategory.COST, "開発コスト"));
    assertThat(saved.getItems())
        .extracting(EvaluationCriterionItem::getWeight)
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(
            new BigDecimal("40"), new BigDecimal("20"), new BigDecimal("25"), new BigDecimal("15"));
  }

  @Test
  @DisplayName("評価基準と各評価項目のIDは、Snowflake IDの採番から得た互いに異なる値になる（DBの自動採番を使わない）")
  void shouldIssueSnowflakeIdsForCriteriaAndItems() {
    givenDefinable();

    service.execute(command());

    EvaluationCriteria saved = savedCriteria();
    List<SnowflakeId> ids = new ArrayList<>();
    ids.add(saved.getId());
    saved.getItems().forEach(item -> ids.add(item.getId()));
    assertThat(ids).doesNotHaveDuplicates().containsExactlyInAnyOrder(ID_1, ID_2, ID_3, ID_4, ID_5);
  }

  @Test
  @DisplayName("権限は対象のプロダクトIDと操作者で、POであるかによって判定する（ACT-02、EVT-PR-001 権限要件）")
  void shouldCheckProductOwnerWithProductIdAndActor() {
    givenDefinable();

    service.execute(command());

    verify(priorityDecisionRoleCheck).isProductOwner(PRODUCT_ID, ACTOR_ID);
  }

  @Test
  @DisplayName("定義したとき、保存の後にEvaluationCriteriaDefined（EVT-PR-001）を1回だけ発行する（後置条件）")
  void shouldPublishDefinedAfterSave() {
    givenDefinable();

    service.execute(command());

    InOrder order = inOrder(evaluationCriteriaRepository, eventPublisher);
    order.verify(evaluationCriteriaRepository).saveAndFlush(any(EvaluationCriteria.class));
    order.verify(eventPublisher).publishEvent(any(EvaluationCriteriaDefined.class));
    order.verifyNoMoreInteractions();
  }

  @Test
  @DisplayName("EvaluationCriteriaDefinedは、評価基準ID・プロダクトID・定義者（操作者）・定義日時（Clockの時刻）を持つ（EVT-PR-001 criteriaId・definedBy・definedAt）")
  void shouldPublishDefinedValues() {
    givenDefinable();

    SnowflakeId id = service.execute(command());

    EvaluationCriteriaDefined event = publishedEvent();
    assertThat(event.criteriaId()).isEqualTo(id);
    assertThat(event.productId()).isEqualTo(PRODUCT_ID);
    assertThat(event.definedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.definedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("操作者がプロダクトのPOでないとき、定義済みであっても権限エラーとなり、定義済みの判定・保存・イベント発行をしない（判定順: 403 → 409）")
  void shouldRejectWhenActorIsNotProductOwner() {
    givenActorIsProductOwner(false);
    lenient().when(evaluationCriteriaRepository.existsByProductId(PRODUCT_ID)).thenReturn(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(PriorityDecisionPermissionDeniedException.class);
    verify(evaluationCriteriaRepository, never()).existsByProductId(any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("プロダクトに評価基準が定義済みのとき、IllegalStateException（409）となり保存もイベント発行もしない（前置条件: 評価基準が未定義であること）")
  void shouldRejectWhenAlreadyDefined() {
    givenActorIsProductOwner(true);
    givenAlreadyDefined(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("同時の定義で保存時に一意制約に違反したとき、IllegalStateException（409）に変換し、DBのメッセージを含めず、イベントを発行しない")
  void shouldConvertUniqueViolationToConflict() {
    givenActorIsProductOwner(true);
    givenAlreadyDefined(false);
    givenIdsIssued();
    String dbMessage =
        "duplicate key value violates unique constraint uk_evaluation_criteria_secret_detail";
    when(evaluationCriteriaRepository.saveAndFlush(any(EvaluationCriteria.class)))
        .thenThrow(new DataIntegrityViolationException(dbMessage));

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .satisfies(
            e ->
                assertThat(e.getMessage())
                    .doesNotContainIgnoringCase("duplicate key")
                    .doesNotContainIgnoringCase("uk_evaluation_criteria_secret_detail"));
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("必須カテゴリ（コスト）の評価項目がないとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（代替フロー3a・制約1）")
  void shouldRejectMissingCategoryWithoutSaving() {
    givenLenientDefinable();
    List<DefineEvaluationCriteriaCommand.Item> items =
        List.of(
            item(EvaluationCategory.VALUE, "顧客価値", "40"),
            item(EvaluationCategory.KANO, "Kano分類", "30"),
            item(EvaluationCategory.RISK, "技術リスク", "30"));

    assertThatThrownBy(() -> service.execute(command(items, REMARKS)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("重みの合計が100でないとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（制約2）")
  void shouldRejectWrongTotalWithoutSaving() {
    givenLenientDefinable();
    List<DefineEvaluationCriteriaCommand.Item> items =
        List.of(
            item(EvaluationCategory.VALUE, "顧客価値", "40"),
            item(EvaluationCategory.KANO, "Kano分類", "20"),
            item(EvaluationCategory.RISK, "技術リスク", "25"),
            item(EvaluationCategory.COST, "開発コスト", "14.99"));

    assertThatThrownBy(() -> service.execute(command(items, REMARKS)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  /** 入力の検査を権限・定義済みの確認の前後どちらで行っても、拒否されることだけを確かめるための用意。 */
  private void givenLenientDefinable() {
    lenient().when(priorityDecisionRoleCheck.isProductOwner(PRODUCT_ID, ACTOR_ID)).thenReturn(true);
    lenient().when(evaluationCriteriaRepository.existsByProductId(PRODUCT_ID)).thenReturn(false);
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(ID_1, ID_2, ID_3, ID_4, ID_5);
  }
}
