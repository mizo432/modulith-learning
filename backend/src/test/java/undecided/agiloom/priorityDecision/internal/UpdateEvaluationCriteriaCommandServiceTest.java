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

import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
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
import org.springframework.dao.OptimisticLockingFailureException;
import undecided.agiloom.priorityDecision.spi.EvaluationCategory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteria;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteriaUpdated;
import undecided.agiloom.priorityDecision.spi.EvaluationCriterionItem;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 評価基準更新コマンドサービスの単体テスト（UC-PR-002 評価基準を更新する）。
 *
 * <p>判定は権限（403、PO のみ、ACT-02・EVT-PR-002 権限要件）→ 評価基準があること（404、前置条件）→ 入力の検証（400、変更理由・
 * 評価項目の規則）の順（docs/plans/issue-1017-plan.md）。保存の後に EVT-PR-002（{@link EvaluationCriteriaUpdated}）を 1 回だけ
 * 発行し、拒否したときは保存も発行もしない。楽観ロックの競合は別の例外に包まずにそのまま伝え、ハンドラが 409 に変換する。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("評価基準更新コマンドサービスの単体テスト（UC-PR-002）")
class UpdateEvaluationCriteriaCommandServiceTest {

  // プロダクト ID・操作者・定義者・評価基準 ID・項目 ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId DEFINED_BY = SnowflakeId.of(8001L);
  private static final SnowflakeId CRITERIA_ID = SnowflakeId.of(9101L);
  private static final SnowflakeId NEW_ID_1 = SnowflakeId.of(9301L);
  private static final SnowflakeId NEW_ID_2 = SnowflakeId.of(9302L);
  private static final SnowflakeId NEW_ID_3 = SnowflakeId.of(9303L);
  private static final SnowflakeId NEW_ID_4 = SnowflakeId.of(9304L);
  private static final SnowflakeId NEW_ID_5 = SnowflakeId.of(9305L);
  private static final String REMARKS = "四半期ごとに見直す";
  private static final String REASON = "リスクの比重を下げ、コストを重視する";
  private static final LocalDateTime DEFINED_AT = LocalDateTime.of(2026, 12, 16, 10, 30);

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 20, 15, 45);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private EvaluationCriteriaRepository evaluationCriteriaRepository;
  @Mock private PriorityDecisionRoleCheck priorityDecisionRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateEvaluationCriteriaCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new UpdateEvaluationCriteriaCommandService(
            evaluationCriteriaRepository,
            priorityDecisionRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  /** 定義済みの評価基準（40・20・25・15、定義者と操作者は別の従業員）。 */
  private static EvaluationCriteria definedCriteria() {
    return EvaluationCriteria.define(
        CRITERIA_ID,
        PRODUCT_ID,
        List.of(
            EvaluationCriterionItem.define(
                SnowflakeId.of(9201L), EvaluationCategory.VALUE, "顧客価値", new BigDecimal("40")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(9202L), EvaluationCategory.KANO, "Kano分類", new BigDecimal("20")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(9203L), EvaluationCategory.RISK, "技術リスク", new BigDecimal("25")),
            EvaluationCriterionItem.define(
                SnowflakeId.of(9204L), EvaluationCategory.COST, "開発コスト", new BigDecimal("15"))),
        REMARKS,
        DEFINED_BY,
        DEFINED_AT);
  }

  private static EvaluationCriterionItemInput input(
      EvaluationCategory category, String name, String weight) {
    return new EvaluationCriterionItemInput(category, name, new BigDecimal(weight));
  }

  /** 定義済みと同じカテゴリと項目名の組のまま、重みを変えた項目（30・20・10・40、合計 100）。 */
  private static List<EvaluationCriterionItemInput> updatedItems() {
    return List.of(
        input(EvaluationCategory.VALUE, "顧客価値", "30"),
        input(EvaluationCategory.KANO, "Kano分類", "20"),
        input(EvaluationCategory.RISK, "技術リスク", "10"),
        input(EvaluationCategory.COST, "開発コスト", "40"));
  }

  private static UpdateEvaluationCriteriaCommand command(
      List<EvaluationCriterionItemInput> items, String reason) {
    return new UpdateEvaluationCriteriaCommand(PRODUCT_ID, items, reason, ACTOR_ID);
  }

  private static UpdateEvaluationCriteriaCommand command() {
    return command(updatedItems(), REASON);
  }

  private void givenActorIsProductOwner(boolean productOwner) {
    when(priorityDecisionRoleCheck.isProductOwner(PRODUCT_ID, ACTOR_ID)).thenReturn(productOwner);
  }

  private void givenCriteria(Optional<EvaluationCriteria> criteria) {
    when(evaluationCriteriaRepository.findByProductId(PRODUCT_ID)).thenReturn(criteria);
  }

  /** 新しい評価項目の採番に備える。組が既存と一致する項目には使われないことがあるため lenient にする。 */
  private void givenIdsIssued() {
    lenient()
        .when(snowflakeIdGenerator.nextIdValue())
        .thenReturn(NEW_ID_1, NEW_ID_2, NEW_ID_3, NEW_ID_4, NEW_ID_5);
  }

  private void givenUpdatable() {
    givenActorIsProductOwner(true);
    givenCriteria(Optional.of(definedCriteria()));
    givenIdsIssued();
    when(evaluationCriteriaRepository.saveAndFlush(any(EvaluationCriteria.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  /** 入力の検査を権限・存在の確認の前後どちらで行っても、拒否されることだけを確かめるための用意。 */
  private void givenLenientUpdatable() {
    lenient().when(priorityDecisionRoleCheck.isProductOwner(PRODUCT_ID, ACTOR_ID)).thenReturn(true);
    lenient()
        .when(evaluationCriteriaRepository.findByProductId(PRODUCT_ID))
        .thenReturn(Optional.of(definedCriteria()));
    givenIdsIssued();
  }

  private EvaluationCriteria savedCriteria() {
    ArgumentCaptor<EvaluationCriteria> captor = ArgumentCaptor.forClass(EvaluationCriteria.class);
    verify(evaluationCriteriaRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private EvaluationCriteriaUpdated publishedEvent() {
    ArgumentCaptor<EvaluationCriteriaUpdated> captor =
        ArgumentCaptor.forClass(EvaluationCriteriaUpdated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(evaluationCriteriaRepository, never()).saveAndFlush(any());
    verify(evaluationCriteriaRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  // ---- 正常系（基本フロー3・5、制約2、後置条件） ----

  @Test
  @DisplayName("POが更新したとき、対象プロダクトの評価基準を入力の評価項目・Clockの更新日時にして保存し、評価基準のIDを返す（基本フロー3・5）")
  void shouldSaveUpdatedCriteria() {
    givenUpdatable();

    SnowflakeId id = service.execute(command());

    EvaluationCriteria saved = savedCriteria();
    assertThat(id).isEqualTo(CRITERIA_ID);
    assertThat(saved.getId()).isEqualTo(CRITERIA_ID);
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
            new BigDecimal("30"), new BigDecimal("20"), new BigDecimal("10"), new BigDecimal("40"));
  }

  @Test
  @DisplayName("更新しても、定義者・定義日時・備考・プロダクトIDは変わらない（備考は UC の修正対象ではない）")
  void shouldKeepDefinitionAttributes() {
    givenUpdatable();

    service.execute(command());

    EvaluationCriteria saved = savedCriteria();
    assertThat(saved.getProductId()).isEqualTo(PRODUCT_ID);
    assertThat(saved.getCreatedBy()).isEqualTo(DEFINED_BY);
    assertThat(saved.getCreatedAt()).isEqualTo(DEFINED_AT);
    assertThat(saved.getRemarks()).isEqualTo(REMARKS);
  }

  @Test
  @DisplayName("評価項目を追加したとき、追加した評価項目のIDはSnowflake IDの採番から得た値になる（DBの自動採番を使わない）")
  void shouldIssueSnowflakeIdForAddedItem() {
    givenUpdatable();
    List<EvaluationCriterionItemInput> items =
        List.of(
            input(EvaluationCategory.VALUE, "顧客価値", "30"),
            input(EvaluationCategory.VALUE, "事業価値", "10"),
            input(EvaluationCategory.KANO, "Kano分類", "20"),
            input(EvaluationCategory.RISK, "技術リスク", "10"),
            input(EvaluationCategory.COST, "開発コスト", "30"));

    service.execute(command(items, REASON));

    EvaluationCriterionItem added =
        savedCriteria().getItems().stream()
            .filter(item -> item.getName().equals("事業価値"))
            .findFirst()
            .orElseThrow();
    assertThat(added.getId()).isIn(NEW_ID_1, NEW_ID_2, NEW_ID_3, NEW_ID_4, NEW_ID_5);
  }

  @Test
  @DisplayName("権限は対象のプロダクトIDと操作者で、POであるかによって判定する（ACT-02、EVT-PR-002 権限要件）")
  void shouldCheckProductOwnerWithProductIdAndActor() {
    givenUpdatable();

    service.execute(command());

    verify(priorityDecisionRoleCheck).isProductOwner(PRODUCT_ID, ACTOR_ID);
  }

  @Test
  @DisplayName("更新したとき、保存の後にEvaluationCriteriaUpdated（EVT-PR-002）を1回だけ発行する（後置条件）")
  void shouldPublishUpdatedAfterSave() {
    givenUpdatable();

    service.execute(command());

    InOrder order = inOrder(evaluationCriteriaRepository, eventPublisher);
    order.verify(evaluationCriteriaRepository).saveAndFlush(any(EvaluationCriteria.class));
    order.verify(eventPublisher).publishEvent(any(EvaluationCriteriaUpdated.class));
    verify(eventPublisher).publishEvent(any(Object.class));
  }

  @Test
  @DisplayName("EvaluationCriteriaUpdatedは、評価基準ID・プロダクトID・更新者（操作者）・更新日時（Clockの時刻）・変更理由を持つ（EVT-PR-002、UC 制約2 変更理由・日時の記録）")
  void shouldPublishUpdatedValues() {
    givenUpdatable();

    service.execute(command());

    EvaluationCriteriaUpdated event = publishedEvent();
    assertThat(event.criteriaId()).isEqualTo(CRITERIA_ID);
    assertThat(event.productId()).isEqualTo(PRODUCT_ID);
    assertThat(event.updatedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.updatedAt()).isEqualTo(FIXED_TIME);
    assertThat(event.reason()).isEqualTo(REASON);
  }

  @Test
  @DisplayName("評価項目と重みが更新前と同じでも、更新として保存しイベントを発行する（変更理由と日時を記録する）")
  void shouldPublishEvenWhenItemsUnchanged() {
    givenUpdatable();
    List<EvaluationCriterionItemInput> sameItems =
        List.of(
            input(EvaluationCategory.VALUE, "顧客価値", "40"),
            input(EvaluationCategory.KANO, "Kano分類", "20"),
            input(EvaluationCategory.RISK, "技術リスク", "25"),
            input(EvaluationCategory.COST, "開発コスト", "15"));

    service.execute(command(sameItems, REASON));

    assertThat(savedCriteria().getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(publishedEvent().reason()).isEqualTo(REASON);
  }

  @Test
  @DisplayName("変更理由が最大文字数（CHANGE_REASON_MAX_LENGTH）ちょうどのとき、更新でき、イベントに全文が入る（ADR-002）")
  void shouldAcceptReasonOfMaxLength() {
    givenUpdatable();
    String reason = "理".repeat(EvaluationCriteria.CHANGE_REASON_MAX_LENGTH);

    service.execute(command(updatedItems(), reason));

    assertThat(publishedEvent().reason()).isEqualTo(reason);
  }

  // ---- 権限と前置条件（403 → 404） ----

  @Test
  @DisplayName("操作者がプロダクトのPOでないとき、権限エラーとなり、評価基準を読まず、保存・イベント発行をしない（判定順: 403 → 404、評価基準の有無を明かさない）")
  void shouldRejectWhenActorIsNotProductOwner() {
    givenActorIsProductOwner(false);
    lenient()
        .when(evaluationCriteriaRepository.findByProductId(PRODUCT_ID))
        .thenReturn(Optional.of(definedCriteria()));

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(PriorityDecisionPermissionDeniedException.class);
    verify(evaluationCriteriaRepository, never()).findByProductId(any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("POだがプロダクトに評価基準が定義されていないとき、EntityNotFoundException（404）となり、新しく作らず、イベントも発行しない（前置条件）")
  void shouldRejectWhenNotDefined() {
    givenActorIsProductOwner(true);
    givenCriteria(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("評価基準が定義されていないとき、入力が規則に反していても404を優先する（判定順: 404 → 400）")
  void shouldReportNotFoundBeforeInputRules() {
    givenActorIsProductOwner(true);
    givenCriteria(Optional.empty());
    givenIdsIssued();
    List<EvaluationCriterionItemInput> wrongTotal =
        List.of(
            input(EvaluationCategory.VALUE, "顧客価値", "40"),
            input(EvaluationCategory.KANO, "Kano分類", "20"),
            input(EvaluationCategory.RISK, "技術リスク", "25"),
            input(EvaluationCategory.COST, "開発コスト", "14.99"));

    assertThatThrownBy(() -> service.execute(command(wrongTotal, " ")))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  // ---- 楽観ロック（version 列） ----

  @Test
  @DisplayName("保存時に楽観ロックの競合が起きたとき、OptimisticLockingFailureExceptionのまま伝え（定義済みの409に変換しない）、イベントを発行しない")
  void shouldPropagateOptimisticLockFailureWithoutPublishing() {
    givenActorIsProductOwner(true);
    givenCriteria(Optional.of(definedCriteria()));
    givenIdsIssued();
    when(evaluationCriteriaRepository.saveAndFlush(any(EvaluationCriteria.class)))
        .thenThrow(
            new OptimisticLockingFailureException(
                "Row was updated or deleted by another transaction: secret_detail"));

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(OptimisticLockingFailureException.class)
        .isNotInstanceOf(IllegalStateException.class);
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("同時の更新が同じ新しい評価項目を加えて保存時に一意制約に違反したとき、OptimisticLockingFailureException（同時更新の409）に変換し、DBのメッセージを含めず、定義済み（IllegalStateException）にせず、イベントを発行しない")
  void shouldConvertUniqueViolationToConcurrentUpdate() {
    givenActorIsProductOwner(true);
    givenCriteria(Optional.of(definedCriteria()));
    givenIdsIssued();
    String dbMessage =
        "duplicate key value violates unique constraint uk_evaluation_criterion_items_category_name";
    when(evaluationCriteriaRepository.saveAndFlush(any(EvaluationCriteria.class)))
        .thenThrow(new DataIntegrityViolationException(dbMessage));

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(OptimisticLockingFailureException.class)
        .isNotInstanceOf(IllegalStateException.class)
        .satisfies(
            e ->
                assertThat(e.getMessage())
                    .doesNotContainIgnoringCase("duplicate key")
                    .doesNotContainIgnoringCase("uk_evaluation_criterion_items_category_name")
                    .doesNotContainIgnoringCase("already defined"));
    verifyNoInteractions(eventPublisher);
  }

  // ---- 入力の検証（400、代替フロー3a・制約1・制約2、BUC-PR-01 制約3、INF-PR-02） ----

  @Test
  @DisplayName("重みの合計が100でないとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（代替フロー3a・制約1）")
  void shouldRejectWrongTotalWithoutSaving() {
    givenLenientUpdatable();
    List<EvaluationCriterionItemInput> items =
        List.of(
            input(EvaluationCategory.VALUE, "顧客価値", "30"),
            input(EvaluationCategory.KANO, "Kano分類", "20"),
            input(EvaluationCategory.RISK, "技術リスク", "10"),
            input(EvaluationCategory.COST, "開発コスト", "40.01"));

    assertThatThrownBy(() -> service.execute(command(items, REASON)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("必須カテゴリ（コスト）の評価項目がないとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（BUC-PR-01 制約3）")
  void shouldRejectMissingCategoryWithoutSaving() {
    givenLenientUpdatable();
    List<EvaluationCriterionItemInput> items =
        List.of(
            input(EvaluationCategory.VALUE, "顧客価値", "40"),
            input(EvaluationCategory.KANO, "Kano分類", "30"),
            input(EvaluationCategory.RISK, "技術リスク", "30"));

    assertThatThrownBy(() -> service.execute(command(items, REASON)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("同じカテゴリに同じ項目名の評価項目が2つあるとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（INF-PR-02 単一性）")
  void shouldRejectDuplicateCategoryAndNameWithoutSaving() {
    givenLenientUpdatable();
    List<EvaluationCriterionItemInput> items =
        List.of(
            input(EvaluationCategory.VALUE, "顧客価値", "20"),
            input(EvaluationCategory.VALUE, "顧客価値", "20"),
            input(EvaluationCategory.KANO, "Kano分類", "20"),
            input(EvaluationCategory.RISK, "技術リスク", "25"),
            input(EvaluationCategory.COST, "開発コスト", "15"));

    assertThatThrownBy(() -> service.execute(command(items, REASON)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("重みが0の評価項目を含むとき、合計が100でもIllegalArgumentExceptionとなり保存もイベント発行もしない（重みは0より大きい）")
  void shouldRejectZeroWeightWithoutSaving() {
    givenLenientUpdatable();
    List<EvaluationCriterionItemInput> items =
        List.of(
            input(EvaluationCategory.VALUE, "顧客価値", "50"),
            input(EvaluationCategory.KANO, "Kano分類", "0"),
            input(EvaluationCategory.RISK, "技術リスク", "25"),
            input(EvaluationCategory.COST, "開発コスト", "25"));

    assertThatThrownBy(() -> service.execute(command(items, REASON)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("変更理由が空・空白だけのとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（UC 制約2 変更理由の記録）")
  void shouldRejectBlankReasonWithoutSaving() {
    givenLenientUpdatable();

    assertThatThrownBy(() -> service.execute(command(updatedItems(), "")))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> service.execute(command(updatedItems(), "  ")))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("変更理由が最大文字数（CHANGE_REASON_MAX_LENGTH）を1文字超えるとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（ADR-002）")
  void shouldRejectTooLongReasonWithoutSaving() {
    givenLenientUpdatable();
    String reason = "理".repeat(EvaluationCriteria.CHANGE_REASON_MAX_LENGTH + 1);

    assertThatThrownBy(() -> service.execute(command(updatedItems(), reason)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }
}
