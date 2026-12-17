package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import undecided.agiloom.priorityDecision.spi.KanoCategory;
import undecided.agiloom.priorityDecision.spi.KanoClassificationResult;
import undecided.agiloom.priorityDecision.spi.KanoClassified;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionBacklogItemQuery;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Kano 分類コマンドサービスの単体テスト（UC-PR-005 Kano分類を行う）。
 *
 * <p>判定は要求項目があること（404、前置条件）→ 要求項目の所属チームの PO であること（403、ACT-02・EVT-PR-004 権限要件）の順
 * （docs/plans/issue-1020-plan.md D3）。要求項目（バックログアイテム）は requirementBacklog の管理対象のため、spi のポート
 * （{@link PriorityDecisionBacklogItemQuery}）で所属チームを照会する（D4）。分類結果がなければ新しく作り、あれば同じ分類結果を
 * 更新する（INF-PR-03 単一性、BR-PR-03、D8）。保存の後に EVT-PR-004（{@link KanoClassified}）を 1 回だけ発行し、拒否したときは
 * 保存も発行もしない。同時の分類による version の競合と一意制約違反は {@link KanoClassificationConflictException} に変換する（D7）。
 * 評価日時はマイクロ秒に切り捨て、保存した値でイベントを作る（D10）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("Kano分類コマンドサービスの単体テスト（UC-PR-005）")
class ClassifyKanoCategoryCommandServiceTest {

  // 要求項目 ID・チーム ID・操作者・前回の評価者・分類結果 ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId PREVIOUS_EVALUATOR = SnowflakeId.of(8001L);
  private static final SnowflakeId NEW_RESULT_ID = SnowflakeId.of(9501L);
  private static final SnowflakeId EXISTING_RESULT_ID = SnowflakeId.of(9401L);
  private static final LocalDateTime PREVIOUS_AT = LocalDateTime.of(2026, 12, 16, 10, 30);

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");

  /** ナノ秒を含む時刻（マイクロ秒への切り捨てを確かめるため）。 */
  private static final LocalDateTime FIXED_TIME_WITH_NANOS =
      LocalDateTime.of(2026, 12, 20, 15, 45, 30, 123_456_789);

  private static final LocalDateTime FIXED_TIME =
      FIXED_TIME_WITH_NANOS.truncatedTo(ChronoUnit.MICROS);
  private static final Clock FIXED_CLOCK =
      Clock.fixed(FIXED_TIME_WITH_NANOS.atZone(ZONE).toInstant(), ZONE);

  @Mock private KanoClassificationResultRepository kanoClassificationResultRepository;
  @Mock private PriorityDecisionBacklogItemQuery backlogItemQuery;
  @Mock private PriorityDecisionRoleCheck priorityDecisionRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private ClassifyKanoCategoryCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new ClassifyKanoCategoryCommandService(
            kanoClassificationResultRepository,
            backlogItemQuery,
            priorityDecisionRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private static ClassifyKanoCategoryCommand command(KanoCategory kanoCategory) {
    return new ClassifyKanoCategoryCommand(BACKLOG_ITEM_ID, kanoCategory, ACTOR_ID);
  }

  /** 前回の分類（魅力的品質、評価者・評価日時は今回と別）。 */
  private static KanoClassificationResult existingResult() {
    return KanoClassificationResult.classify(
        EXISTING_RESULT_ID, BACKLOG_ITEM_ID, KanoCategory.ATTRACTIVE, PREVIOUS_EVALUATOR, PREVIOUS_AT);
  }

  private void givenBacklogItemInTeam() {
    when(backlogItemQuery.findScrumTeamId(BACKLOG_ITEM_ID)).thenReturn(Optional.of(SCRUM_TEAM_ID));
  }

  private void givenActorIsProductOwnerOfTeam(boolean productOwner) {
    when(priorityDecisionRoleCheck.isProductOwnerOfTeam(SCRUM_TEAM_ID, ACTOR_ID))
        .thenReturn(productOwner);
  }

  private void givenSaveReturnsArgument() {
    when(kanoClassificationResultRepository.saveAndFlush(any(KanoClassificationResult.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  /** 分類結果のない要求項目を、所属チームの PO が分類できる状態にする。 */
  private void givenFirstClassification() {
    givenBacklogItemInTeam();
    givenActorIsProductOwnerOfTeam(true);
    when(kanoClassificationResultRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
        .thenReturn(Optional.empty());
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_RESULT_ID);
    givenSaveReturnsArgument();
  }

  /** 分類済み（魅力的品質）の要求項目を、所属チームの PO が分類し直せる状態にする。 */
  private void givenReclassification() {
    givenBacklogItemInTeam();
    givenActorIsProductOwnerOfTeam(true);
    when(kanoClassificationResultRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
        .thenReturn(Optional.of(existingResult()));
    givenSaveReturnsArgument();
  }

  private KanoClassificationResult savedResult() {
    ArgumentCaptor<KanoClassificationResult> captor =
        ArgumentCaptor.forClass(KanoClassificationResult.class);
    verify(kanoClassificationResultRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private KanoClassified publishedEvent() {
    ArgumentCaptor<KanoClassified> captor = ArgumentCaptor.forClass(KanoClassified.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(kanoClassificationResultRepository, never()).saveAndFlush(any());
    verify(kanoClassificationResultRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Nested
  @DisplayName("初めての分類（基本フロー2〜5、INF-PR-03 未分類→分類済み）")
  class FirstClassification {

    @Test
    @DisplayName("分類結果のない要求項目を分類したとき、採番したIDで要求項目ID・Kanoカテゴリ・操作者・Clockの評価日時の分類結果を保存し、保存した分類結果を返す（BUC-PR-02 制約2）")
    void shouldSaveNewResult() {
      givenFirstClassification();

      KanoClassificationResult result = service.execute(command(KanoCategory.ATTRACTIVE));

      KanoClassificationResult saved = savedResult();
      assertThat(saved.getId()).isEqualTo(NEW_RESULT_ID);
      assertThat(saved.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(saved.getKanoCategory()).isEqualTo(KanoCategory.ATTRACTIVE);
      assertThat(saved.getEvaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(saved.getEvaluatedAt()).isEqualTo(FIXED_TIME);
      assertThat(result).isSameAs(saved);
    }

    @Test
    @DisplayName("Clockの時刻がナノ秒を含むとき、保存する評価日時はマイクロ秒に切り捨てた値になる（D10）")
    void shouldTruncateEvaluatedAtToMicros() {
      givenFirstClassification();

      service.execute(command(KanoCategory.ATTRACTIVE));

      assertThat(savedResult().getEvaluatedAt())
          .isEqualTo(FIXED_TIME)
          .isNotEqualTo(FIXED_TIME_WITH_NANOS);
    }

    @Test
    @DisplayName("権限は要求項目の所属チームIDと操作者で、チームのPOであるかによって判定する（ACT-02、EVT-PR-004 権限要件、D4）")
    void shouldCheckProductOwnerOfTeam() {
      givenFirstClassification();

      service.execute(command(KanoCategory.ATTRACTIVE));

      verify(backlogItemQuery).findScrumTeamId(BACKLOG_ITEM_ID);
      verify(priorityDecisionRoleCheck).isProductOwnerOfTeam(SCRUM_TEAM_ID, ACTOR_ID);
    }

    @Test
    @DisplayName("分類したとき、保存の後にKanoClassified（EVT-PR-004）を1回だけ発行する（後置条件）")
    void shouldPublishAfterSave() {
      givenFirstClassification();

      service.execute(command(KanoCategory.ATTRACTIVE));

      InOrder order = inOrder(kanoClassificationResultRepository, eventPublisher);
      order.verify(kanoClassificationResultRepository).saveAndFlush(any(KanoClassificationResult.class));
      order.verify(eventPublisher).publishEvent(any(KanoClassified.class));
      verify(eventPublisher).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("KanoClassifiedは、分類結果ID・要求項目ID・Kanoカテゴリ・評価者（操作者）・評価日時（切り捨てたClockの時刻）を持つ（EVT-PR-004）")
    void shouldPublishEventValues() {
      givenFirstClassification();

      service.execute(command(KanoCategory.ATTRACTIVE));

      KanoClassified event = publishedEvent();
      assertThat(event.kanoResultId()).isEqualTo(NEW_RESULT_ID);
      assertThat(event.backlogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(event.kanoCategory()).isEqualTo(KanoCategory.ATTRACTIVE);
      assertThat(event.evaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(event.evaluatedAt()).isEqualTo(FIXED_TIME);
    }

    @Test
    @DisplayName("イベントは保存したエンティティ（saveAndFlushの戻り値）の値から作る（D10）")
    void shouldPublishFromSavedEntity() {
      givenBacklogItemInTeam();
      givenActorIsProductOwnerOfTeam(true);
      when(kanoClassificationResultRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
          .thenReturn(Optional.empty());
      when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_RESULT_ID);
      KanoClassificationResult persisted =
          KanoClassificationResult.classify(
              EXISTING_RESULT_ID,
              BACKLOG_ITEM_ID,
              KanoCategory.ATTRACTIVE,
              ACTOR_ID,
              FIXED_TIME);
      when(kanoClassificationResultRepository.saveAndFlush(any(KanoClassificationResult.class)))
          .thenReturn(persisted);

      KanoClassificationResult result = service.execute(command(KanoCategory.ATTRACTIVE));

      assertThat(result).isSameAs(persisted);
      assertThat(publishedEvent().kanoResultId()).isEqualTo(EXISTING_RESULT_ID);
    }
  }

  @Nested
  @DisplayName("分類し直し（BUC-PR-02 アクティビティ6、INF-PR-03 分類済み→分類済み、BR-PR-03、D8）")
  class Reclassification {

    @Test
    @DisplayName("分類済みの要求項目を分類し直したとき、同じ分類結果（同じID）を新しいKanoカテゴリ・操作者・Clockの評価日時で保存し、IDを採番しない")
    void shouldUpdateExistingResult() {
      givenReclassification();

      KanoClassificationResult result = service.execute(command(KanoCategory.MUST_BE));

      KanoClassificationResult saved = savedResult();
      assertThat(saved.getId()).isEqualTo(EXISTING_RESULT_ID);
      assertThat(saved.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(saved.getKanoCategory()).isEqualTo(KanoCategory.MUST_BE);
      assertThat(saved.getEvaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(saved.getEvaluatedAt()).isEqualTo(FIXED_TIME);
      assertThat(saved.getCreatedAt()).isEqualTo(PREVIOUS_AT);
      assertThat(result).isSameAs(saved);
      verifyNoInteractions(snowflakeIdGenerator);
    }

    @Test
    @DisplayName("分類し直したとき、既存の分類結果IDと新しいKanoカテゴリを持つKanoClassifiedを1回だけ発行する")
    void shouldPublishWithExistingResultId() {
      givenReclassification();

      service.execute(command(KanoCategory.MUST_BE));

      KanoClassified event = publishedEvent();
      assertThat(event.kanoResultId()).isEqualTo(EXISTING_RESULT_ID);
      assertThat(event.kanoCategory()).isEqualTo(KanoCategory.MUST_BE);
      assertThat(event.evaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(event.evaluatedAt()).isEqualTo(FIXED_TIME);
    }

    @Test
    @DisplayName("前回と同じKanoカテゴリで分類し直したときも、評価者・評価日時を更新して保存し、イベントを発行する（D8）")
    void shouldSaveAndPublishEvenWhenCategoryUnchanged() {
      givenReclassification();

      service.execute(command(KanoCategory.ATTRACTIVE));

      KanoClassificationResult saved = savedResult();
      assertThat(saved.getKanoCategory()).isEqualTo(KanoCategory.ATTRACTIVE);
      assertThat(saved.getEvaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(saved.getEvaluatedAt()).isEqualTo(FIXED_TIME);
      assertThat(publishedEvent().evaluatedBy()).isEqualTo(ACTOR_ID);
    }
  }

  @Nested
  @DisplayName("前置条件と権限（404 → 403、D3）")
  class PreconditionAndPermission {

    @Test
    @DisplayName("要求項目が存在しないとき、EntityNotFoundException（404）となり、メッセージは既存の要求項目なしと同じ書式で、権限の判定・保存・発行をしない（前置条件）")
    void shouldRejectMissingBacklogItem() {
      when(backlogItemQuery.findScrumTeamId(BACKLOG_ITEM_ID)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> service.execute(command(KanoCategory.ATTRACTIVE)))
          .isInstanceOf(EntityNotFoundException.class)
          .hasMessage("Backlog item not found: " + BACKLOG_ITEM_ID.value());
      verifyNoInteractions(priorityDecisionRoleCheck);
      assertNothingSavedOrPublished();
    }

    @Test
    @DisplayName("操作者が所属チームのPOでないとき、PriorityDecisionPermissionDeniedException（403）となり、保存・発行をしない")
    void shouldRejectNonProductOwner() {
      givenBacklogItemInTeam();
      givenActorIsProductOwnerOfTeam(false);
      lenient()
          .when(kanoClassificationResultRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
          .thenReturn(Optional.of(existingResult()));

      assertThatThrownBy(() -> service.execute(command(KanoCategory.ATTRACTIVE)))
          .isInstanceOf(PriorityDecisionPermissionDeniedException.class);
      assertNothingSavedOrPublished();
    }
  }

  @Nested
  @DisplayName("同時の分類（409、D7）")
  class Concurrency {

    @Test
    @DisplayName("保存時にversionの競合（OptimisticLockingFailureException）が起きたとき、KanoClassificationConflictExceptionに変換し、ORMのメッセージを含めず、イベントを発行しない")
    void shouldConvertOptimisticLockFailure() {
      givenBacklogItemInTeam();
      givenActorIsProductOwnerOfTeam(true);
      when(kanoClassificationResultRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
          .thenReturn(Optional.of(existingResult()));
      when(kanoClassificationResultRepository.saveAndFlush(any(KanoClassificationResult.class)))
          .thenThrow(
              new OptimisticLockingFailureException(
                  "Row was updated or deleted by another transaction: secret_detail"));

      assertThatThrownBy(() -> service.execute(command(KanoCategory.MUST_BE)))
          .isInstanceOf(KanoClassificationConflictException.class)
          .satisfies(
              e ->
                  assertThat(e.getMessage())
                      .doesNotContainIgnoringCase("secret_detail")
                      .doesNotContainIgnoringCase("another transaction")
                      .doesNotContainIgnoringCase("evaluation criteria")
                      .doesNotContainIgnoringCase("value score"));
      verifyNoInteractions(eventPublisher);
    }

    @Test
    @DisplayName("初めての分類が同時に行われ一意制約に違反したとき（DataIntegrityViolationException）、KanoClassificationConflictExceptionに変換し、DBのメッセージを含めず、イベントを発行しない")
    void shouldConvertUniqueViolation() {
      givenBacklogItemInTeam();
      givenActorIsProductOwnerOfTeam(true);
      when(kanoClassificationResultRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
          .thenReturn(Optional.empty());
      when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_RESULT_ID);
      when(kanoClassificationResultRepository.saveAndFlush(any(KanoClassificationResult.class)))
          .thenThrow(
              new DataIntegrityViolationException(
                  "duplicate key value violates unique constraint"
                      + " uk_kano_classification_results_backlog_item"));

      assertThatThrownBy(() -> service.execute(command(KanoCategory.ATTRACTIVE)))
          .isInstanceOf(KanoClassificationConflictException.class)
          .satisfies(
              e ->
                  assertThat(e.getMessage())
                      .doesNotContainIgnoringCase("duplicate key")
                      .doesNotContainIgnoringCase("uk_kano_classification_results_backlog_item")
                      .doesNotContainIgnoringCase("evaluation criteria")
                      .doesNotContainIgnoringCase("value score"));
      verifyNoInteractions(eventPublisher);
    }
  }
}
