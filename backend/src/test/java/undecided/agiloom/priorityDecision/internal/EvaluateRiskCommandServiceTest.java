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
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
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
import undecided.agiloom.priorityDecision.spi.PriorityDecisionBacklogItemQuery;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.agiloom.priorityDecision.spi.RiskAssessment;
import undecided.agiloom.priorityDecision.spi.RiskEvaluated;
import undecided.agiloom.priorityDecision.spi.RiskLevel;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * リスク評価コマンドサービスの単体テスト（UC-PR-006 リスクを評価する）。
 *
 * <p>判定は要求項目があること（404、前置条件）→ 要求項目の所属チームの PO または開発者であること（403、ACT-02・ACT-04、
 * BUC-PR-02 アクティビティ3）の順。要求項目（バックログアイテム）は requirementBacklog の管理対象のため、spi のポート
 * （{@link PriorityDecisionBacklogItemQuery}）で所属チームを照会する。評価結果がなければ新しく作り、あれば同じ評価結果を更新する
 * （docs/plans/issue-1021-plan.md M7）。保存の後に EVT-PR-005（{@link RiskEvaluated}）を 1 回だけ発行し、拒否したときは保存も発行も
 * しない（後置条件）。同時の評価による version の競合と一意制約違反は {@link RiskAssessmentConflictException} に変換する。評価日時は
 * マイクロ秒に切り捨て、保存した値でイベントを作る。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("リスク評価コマンドサービスの単体テスト（UC-PR-006）")
class EvaluateRiskCommandServiceTest {

  // 要求項目 ID・チーム ID・操作者・前回の評価者・評価結果 ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId PREVIOUS_EVALUATOR = SnowflakeId.of(8001L);
  private static final SnowflakeId NEW_ASSESSMENT_ID = SnowflakeId.of(9701L);
  private static final SnowflakeId EXISTING_ASSESSMENT_ID = SnowflakeId.of(9601L);
  private static final LocalDateTime PREVIOUS_AT = LocalDateTime.of(2026, 12, 16, 10, 30);

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");

  /** ナノ秒を含む時刻（マイクロ秒への切り捨てを確かめるため）。 */
  private static final LocalDateTime FIXED_TIME_WITH_NANOS =
      LocalDateTime.of(2026, 12, 20, 15, 45, 30, 123_456_789);

  private static final LocalDateTime FIXED_TIME =
      FIXED_TIME_WITH_NANOS.truncatedTo(ChronoUnit.MICROS);
  private static final Clock FIXED_CLOCK =
      Clock.fixed(FIXED_TIME_WITH_NANOS.atZone(ZONE).toInstant(), ZONE);

  @Mock private RiskAssessmentRepository riskAssessmentRepository;
  @Mock private PriorityDecisionBacklogItemQuery backlogItemQuery;
  @Mock private PriorityDecisionRoleCheck priorityDecisionRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private EvaluateRiskCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new EvaluateRiskCommandService(
            riskAssessmentRepository,
            backlogItemQuery,
            priorityDecisionRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private static EvaluateRiskCommand command(
      RiskLevel riskLevel, @Nullable BigDecimal probability, @Nullable BigDecimal impact) {
    return new EvaluateRiskCommand(BACKLOG_ITEM_ID, riskLevel, probability, impact, ACTOR_ID);
  }

  private static EvaluateRiskCommand command(RiskLevel riskLevel) {
    return command(riskLevel, new BigDecimal("0.30"), new BigDecimal("7.50"));
  }

  /** 前回の評価（高、発生確率 0.80・影響度 9.00、評価者・評価日時は今回と別）。 */
  private static RiskAssessment existingAssessment() {
    return RiskAssessment.evaluate(
        EXISTING_ASSESSMENT_ID,
        BACKLOG_ITEM_ID,
        RiskLevel.HIGH,
        new BigDecimal("0.80"),
        new BigDecimal("9.00"),
        PREVIOUS_EVALUATOR,
        PREVIOUS_AT);
  }

  private void givenBacklogItemInTeam() {
    when(backlogItemQuery.findScrumTeamId(BACKLOG_ITEM_ID)).thenReturn(Optional.of(SCRUM_TEAM_ID));
  }

  private void givenActorIsProductOwnerOrDeveloperOfTeam(boolean allowed) {
    when(priorityDecisionRoleCheck.isProductOwnerOrDeveloperOfTeam(SCRUM_TEAM_ID, ACTOR_ID))
        .thenReturn(allowed);
  }

  private void givenSaveReturnsArgument() {
    when(riskAssessmentRepository.saveAndFlush(any(RiskAssessment.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  /** 評価結果のない要求項目を、所属チームの PO または開発者が評価できる状態にする。 */
  private void givenFirstEvaluation() {
    givenBacklogItemInTeam();
    givenActorIsProductOwnerOrDeveloperOfTeam(true);
    when(riskAssessmentRepository.findByBacklogItemId(BACKLOG_ITEM_ID)).thenReturn(Optional.empty());
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_ASSESSMENT_ID);
    givenSaveReturnsArgument();
  }

  /** 評価済み（高）の要求項目を、所属チームの PO または開発者が評価し直せる状態にする。 */
  private void givenReevaluation() {
    givenBacklogItemInTeam();
    givenActorIsProductOwnerOrDeveloperOfTeam(true);
    when(riskAssessmentRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
        .thenReturn(Optional.of(existingAssessment()));
    givenSaveReturnsArgument();
  }

  private RiskAssessment savedAssessment() {
    ArgumentCaptor<RiskAssessment> captor = ArgumentCaptor.forClass(RiskAssessment.class);
    verify(riskAssessmentRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private RiskEvaluated publishedEvent() {
    ArgumentCaptor<RiskEvaluated> captor = ArgumentCaptor.forClass(RiskEvaluated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(riskAssessmentRepository, never()).saveAndFlush(any());
    verify(riskAssessmentRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Nested
  @DisplayName("初めての評価（基本フロー2〜6）")
  class FirstEvaluation {

    @Test
    @DisplayName("評価結果のない要求項目を評価したとき、採番したIDで要求項目ID・リスクレベル・発生確率・影響度・操作者・Clockの評価日時の評価結果を保存し、保存した評価結果を返す（BUC-PR-02 制約2）")
    void shouldSaveNewAssessment() {
      givenFirstEvaluation();

      RiskAssessment result = service.execute(command(RiskLevel.MEDIUM));

      RiskAssessment saved = savedAssessment();
      assertThat(saved.getId()).isEqualTo(NEW_ASSESSMENT_ID);
      assertThat(saved.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(saved.getRiskLevel()).isEqualTo(RiskLevel.MEDIUM);
      assertThat(saved.getProbability()).isEqualByComparingTo("0.30");
      assertThat(saved.getImpact()).isEqualByComparingTo("7.50");
      assertThat(saved.getEvaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(saved.getEvaluatedAt()).isEqualTo(FIXED_TIME);
      assertThat(result).isSameAs(saved);
    }

    @Test
    @DisplayName("発生確率・影響度を省略したコマンドでも評価でき、どちらもnullで保存する（M3）")
    void shouldSaveWithoutProbabilityAndImpact() {
      givenFirstEvaluation();

      service.execute(command(RiskLevel.LOW, null, null));

      RiskAssessment saved = savedAssessment();
      assertThat(saved.getRiskLevel()).isEqualTo(RiskLevel.LOW);
      assertThat(saved.getProbability()).isNull();
      assertThat(saved.getImpact()).isNull();
    }

    @Test
    @DisplayName("Clockの時刻がナノ秒を含むとき、保存する評価日時はマイクロ秒に切り捨てた値になる（spec 実装方針）")
    void shouldTruncateEvaluatedAtToMicros() {
      givenFirstEvaluation();

      service.execute(command(RiskLevel.HIGH));

      assertThat(savedAssessment().getEvaluatedAt())
          .isEqualTo(FIXED_TIME)
          .isNotEqualTo(FIXED_TIME_WITH_NANOS);
    }

    @Test
    @DisplayName("権限は要求項目の所属チームIDと操作者で、チームのPOまたは開発者であるかによって判定する（ACT-02・ACT-04）")
    void shouldCheckProductOwnerOrDeveloperOfTeam() {
      givenFirstEvaluation();

      service.execute(command(RiskLevel.HIGH));

      verify(backlogItemQuery).findScrumTeamId(BACKLOG_ITEM_ID);
      verify(priorityDecisionRoleCheck).isProductOwnerOrDeveloperOfTeam(SCRUM_TEAM_ID, ACTOR_ID);
    }

    @Test
    @DisplayName("評価したとき、保存の後にRiskEvaluated（EVT-PR-005）を1回だけ発行する（後置条件）")
    void shouldPublishAfterSave() {
      givenFirstEvaluation();

      service.execute(command(RiskLevel.HIGH));

      InOrder order = inOrder(riskAssessmentRepository, eventPublisher);
      order.verify(riskAssessmentRepository).saveAndFlush(any(RiskAssessment.class));
      order.verify(eventPublisher).publishEvent(any(RiskEvaluated.class));
      verify(eventPublisher).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("RiskEvaluatedは、評価結果ID・要求項目ID・リスクレベル・評価者（操作者）・評価日時（切り捨てたClockの時刻）を持つ（EVT-PR-005、M9）")
    void shouldPublishEventValues() {
      givenFirstEvaluation();

      service.execute(command(RiskLevel.HIGH));

      RiskEvaluated event = publishedEvent();
      assertThat(event.riskId()).isEqualTo(NEW_ASSESSMENT_ID);
      assertThat(event.backlogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(event.riskLevel()).isEqualTo(RiskLevel.HIGH);
      assertThat(event.evaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(event.evaluatedAt()).isEqualTo(FIXED_TIME);
    }

    @Test
    @DisplayName("イベントは保存したエンティティ（saveAndFlushの戻り値）の値から作る")
    void shouldPublishFromSavedEntity() {
      givenBacklogItemInTeam();
      givenActorIsProductOwnerOrDeveloperOfTeam(true);
      when(riskAssessmentRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
          .thenReturn(Optional.empty());
      when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_ASSESSMENT_ID);
      RiskAssessment persisted =
          RiskAssessment.evaluate(
              EXISTING_ASSESSMENT_ID,
              BACKLOG_ITEM_ID,
              RiskLevel.LOW,
              null,
              null,
              PREVIOUS_EVALUATOR,
              PREVIOUS_AT);
      when(riskAssessmentRepository.saveAndFlush(any(RiskAssessment.class))).thenReturn(persisted);

      RiskAssessment result = service.execute(command(RiskLevel.HIGH));

      assertThat(result).isSameAs(persisted);
      RiskEvaluated event = publishedEvent();
      assertThat(event.riskId()).isEqualTo(EXISTING_ASSESSMENT_ID);
      assertThat(event.riskLevel()).isEqualTo(RiskLevel.LOW);
      assertThat(event.evaluatedBy()).isEqualTo(PREVIOUS_EVALUATOR);
      assertThat(event.evaluatedAt()).isEqualTo(PREVIOUS_AT);
    }
  }

  @Nested
  @DisplayName("評価し直し（BUC-PR-02 アクティビティ6、M7）")
  class Reevaluation {

    @Test
    @DisplayName("評価済みの要求項目を評価し直したとき、同じ評価結果（同じID）を新しいリスクレベル・発生確率・影響度・操作者・Clockの評価日時で保存し、IDを採番しない")
    void shouldUpdateExistingAssessment() {
      givenReevaluation();

      RiskAssessment result = service.execute(command(RiskLevel.LOW));

      RiskAssessment saved = savedAssessment();
      assertThat(saved.getId()).isEqualTo(EXISTING_ASSESSMENT_ID);
      assertThat(saved.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(saved.getRiskLevel()).isEqualTo(RiskLevel.LOW);
      assertThat(saved.getProbability()).isEqualByComparingTo("0.30");
      assertThat(saved.getImpact()).isEqualByComparingTo("7.50");
      assertThat(saved.getEvaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(saved.getEvaluatedAt()).isEqualTo(FIXED_TIME);
      assertThat(saved.getCreatedAt()).isEqualTo(PREVIOUS_AT);
      assertThat(result).isSameAs(saved);
      verifyNoInteractions(snowflakeIdGenerator);
    }

    @Test
    @DisplayName("発生確率・影響度を省略して評価し直したとき、前回の値を残さずnullで保存する（PUTの置き換え、計画の設計判断）")
    void shouldClearOmittedValuesOnReevaluation() {
      givenReevaluation();

      service.execute(command(RiskLevel.MEDIUM, null, null));

      RiskAssessment saved = savedAssessment();
      assertThat(saved.getProbability()).isNull();
      assertThat(saved.getImpact()).isNull();
    }

    @Test
    @DisplayName("評価し直したとき、既存の評価結果IDと新しいリスクレベルを持つRiskEvaluatedを1回だけ発行する")
    void shouldPublishWithExistingAssessmentId() {
      givenReevaluation();

      service.execute(command(RiskLevel.LOW));

      RiskEvaluated event = publishedEvent();
      assertThat(event.riskId()).isEqualTo(EXISTING_ASSESSMENT_ID);
      assertThat(event.riskLevel()).isEqualTo(RiskLevel.LOW);
      assertThat(event.evaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(event.evaluatedAt()).isEqualTo(FIXED_TIME);
    }

    @Test
    @DisplayName("前回と同じ値で評価し直したときも、評価者・評価日時を更新して保存し、イベントを発行する（#1020 D8と同じ扱い）")
    void shouldSaveAndPublishEvenWhenValuesUnchanged() {
      givenReevaluation();

      service.execute(command(RiskLevel.HIGH, new BigDecimal("0.80"), new BigDecimal("9.00")));

      RiskAssessment saved = savedAssessment();
      assertThat(saved.getRiskLevel()).isEqualTo(RiskLevel.HIGH);
      assertThat(saved.getEvaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(saved.getEvaluatedAt()).isEqualTo(FIXED_TIME);
      assertThat(publishedEvent().evaluatedBy()).isEqualTo(ACTOR_ID);
    }
  }

  @Nested
  @DisplayName("前置条件と権限（404 → 403）")
  class PreconditionAndPermission {

    @Test
    @DisplayName("要求項目が存在しないとき、EntityNotFoundException（404）となり、メッセージは既存の要求項目なしと同じ書式で、権限の判定・保存・発行をしない（前置条件）")
    void shouldRejectMissingBacklogItem() {
      when(backlogItemQuery.findScrumTeamId(BACKLOG_ITEM_ID)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> service.execute(command(RiskLevel.HIGH)))
          .isInstanceOf(EntityNotFoundException.class)
          .hasMessage("Backlog item not found: " + BACKLOG_ITEM_ID.value());
      verifyNoInteractions(priorityDecisionRoleCheck);
      assertNothingSavedOrPublished();
    }

    @Test
    @DisplayName("操作者が所属チームのPOでも開発者でもないとき、PriorityDecisionPermissionDeniedException（403）となり、保存・発行をしない")
    void shouldRejectOtherEmployees() {
      givenBacklogItemInTeam();
      givenActorIsProductOwnerOrDeveloperOfTeam(false);
      lenient()
          .when(riskAssessmentRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
          .thenReturn(Optional.of(existingAssessment()));

      assertThatThrownBy(() -> service.execute(command(RiskLevel.HIGH)))
          .isInstanceOf(PriorityDecisionPermissionDeniedException.class);
      assertNothingSavedOrPublished();
    }
  }

  @Nested
  @DisplayName("同時の評価（409）")
  class Concurrency {

    @Test
    @DisplayName("保存時にversionの競合（OptimisticLockingFailureException）が起きたとき、RiskAssessmentConflictExceptionに変換し、ORMのメッセージや他の操作の文言を含めず、イベントを発行しない")
    void shouldConvertOptimisticLockFailure() {
      givenBacklogItemInTeam();
      givenActorIsProductOwnerOrDeveloperOfTeam(true);
      when(riskAssessmentRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
          .thenReturn(Optional.of(existingAssessment()));
      when(riskAssessmentRepository.saveAndFlush(any(RiskAssessment.class)))
          .thenThrow(
              new OptimisticLockingFailureException(
                  "Row was updated or deleted by another transaction: secret_detail"));

      assertThatThrownBy(() -> service.execute(command(RiskLevel.LOW)))
          .isInstanceOf(RiskAssessmentConflictException.class)
          .satisfies(
              e ->
                  assertThat(e.getMessage())
                      .doesNotContainIgnoringCase("secret_detail")
                      .doesNotContainIgnoringCase("another transaction")
                      .doesNotContainIgnoringCase("evaluation criteria")
                      .doesNotContainIgnoringCase("value score")
                      .doesNotContainIgnoringCase("kano"));
      verifyNoInteractions(eventPublisher);
    }

    @Test
    @DisplayName("初めての評価が同時に行われ一意制約に違反したとき（DataIntegrityViolationException）、RiskAssessmentConflictExceptionに変換し、DBのメッセージを含めず、イベントを発行しない")
    void shouldConvertUniqueViolation() {
      givenBacklogItemInTeam();
      givenActorIsProductOwnerOrDeveloperOfTeam(true);
      when(riskAssessmentRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
          .thenReturn(Optional.empty());
      when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_ASSESSMENT_ID);
      when(riskAssessmentRepository.saveAndFlush(any(RiskAssessment.class)))
          .thenThrow(
              new DataIntegrityViolationException(
                  "duplicate key value violates unique constraint uk_risk_assessments_backlog_item"));

      assertThatThrownBy(() -> service.execute(command(RiskLevel.HIGH)))
          .isInstanceOf(RiskAssessmentConflictException.class)
          .satisfies(
              e ->
                  assertThat(e.getMessage())
                      .doesNotContainIgnoringCase("duplicate key")
                      .doesNotContainIgnoringCase("uk_risk_assessments_backlog_item")
                      .doesNotContainIgnoringCase("evaluation criteria")
                      .doesNotContainIgnoringCase("value score")
                      .doesNotContainIgnoringCase("kano"));
      verifyNoInteractions(eventPublisher);
    }
  }
}
