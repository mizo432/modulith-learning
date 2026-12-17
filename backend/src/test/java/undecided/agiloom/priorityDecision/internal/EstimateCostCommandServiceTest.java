package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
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
import undecided.agiloom.priorityDecision.spi.CostEstimate;
import undecided.agiloom.priorityDecision.spi.CostEstimated;
import undecided.agiloom.priorityDecision.spi.CostUnit;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionBacklogItemQuery;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * コスト見積りコマンドサービスの単体テスト（UC-PR-007 コストを見積もる）。
 *
 * <p>判定は要求項目があること（404、前置条件）→ 要求項目の所属チームの開発者であること（403、関連アクター ACT-04、
 * docs/plans/issue-1022-plan.md M2）の順。PO と SM には許さないため、PO も許す判定（isProductOwnerOrDeveloperOfTeam）は使わない。
 * 要求項目（バックログアイテム）は requirementBacklog の管理対象のため、spi のポート（{@link PriorityDecisionBacklogItemQuery}）で
 * 所属チームを照会する。見積りがなければ新しく作り、あれば同じ見積りを更新する（M6・M10）。保存の後に EVT-PR-006
 * （{@link CostEstimated}）を 1 回だけ発行し、拒否したときは保存も発行もしない（後置条件）。同時の見積もりによる version の競合と
 * 一意制約違反は {@link CostEstimateConflictException} に変換する（2009）。見積もり日時はマイクロ秒に切り捨て、保存した値で
 * イベントを作る。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("コスト見積りコマンドサービスの単体テスト（UC-PR-007）")
class EstimateCostCommandServiceTest {

  // 要求項目 ID・チーム ID・操作者・前回の見積もり者・見積り ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId PREVIOUS_ESTIMATOR = SnowflakeId.of(8004L);
  private static final SnowflakeId NEW_COST_ID = SnowflakeId.of(9901L);
  private static final SnowflakeId EXISTING_COST_ID = SnowflakeId.of(9801L);
  private static final LocalDateTime PREVIOUS_AT = LocalDateTime.of(2026, 12, 16, 10, 30);

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");

  /** ナノ秒を含む時刻（マイクロ秒への切り捨てを確かめるため）。 */
  private static final LocalDateTime FIXED_TIME_WITH_NANOS =
      LocalDateTime.of(2026, 12, 20, 15, 45, 30, 123_456_789);

  private static final LocalDateTime FIXED_TIME =
      FIXED_TIME_WITH_NANOS.truncatedTo(ChronoUnit.MICROS);
  private static final Clock FIXED_CLOCK =
      Clock.fixed(FIXED_TIME_WITH_NANOS.atZone(ZONE).toInstant(), ZONE);

  @Mock private CostEstimateRepository costEstimateRepository;
  @Mock private PriorityDecisionBacklogItemQuery backlogItemQuery;
  @Mock private PriorityDecisionRoleCheck priorityDecisionRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private EstimateCostCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new EstimateCostCommandService(
            costEstimateRepository,
            backlogItemQuery,
            priorityDecisionRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private static EstimateCostCommand command(
      int implementationCost, @Nullable Integer maintenanceCost, CostUnit costUnit) {
    return new EstimateCostCommand(
        BACKLOG_ITEM_ID, implementationCost, maintenanceCost, costUnit, ACTOR_ID);
  }

  private static EstimateCostCommand command() {
    return command(5, 3, CostUnit.STORY_POINT);
  }

  /** 前回の見積り（人日、実装 13・維持 8、見積もり者・見積もり日時は今回と別）。 */
  private static CostEstimate existingEstimate() {
    return CostEstimate.estimate(
        EXISTING_COST_ID,
        BACKLOG_ITEM_ID,
        13,
        8,
        CostUnit.PERSON_DAY,
        PREVIOUS_ESTIMATOR,
        PREVIOUS_AT);
  }

  private void givenBacklogItemInTeam() {
    when(backlogItemQuery.findScrumTeamId(BACKLOG_ITEM_ID)).thenReturn(Optional.of(SCRUM_TEAM_ID));
  }

  private void givenActorIsDeveloperOfTeam(boolean allowed) {
    when(priorityDecisionRoleCheck.isDeveloperOfTeam(SCRUM_TEAM_ID, ACTOR_ID)).thenReturn(allowed);
  }

  private void givenSaveReturnsArgument() {
    when(costEstimateRepository.saveAndFlush(any(CostEstimate.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  /** 見積りのない要求項目を、所属チームの開発者が見積もれる状態にする。 */
  private void givenFirstEstimation() {
    givenBacklogItemInTeam();
    givenActorIsDeveloperOfTeam(true);
    when(costEstimateRepository.findByBacklogItemId(BACKLOG_ITEM_ID)).thenReturn(Optional.empty());
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_COST_ID);
    givenSaveReturnsArgument();
  }

  /** 見積もり済み（人日、実装 13・維持 8）の要求項目を、所属チームの開発者が見積もり直せる状態にする。 */
  private void givenReestimation() {
    givenBacklogItemInTeam();
    givenActorIsDeveloperOfTeam(true);
    when(costEstimateRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
        .thenReturn(Optional.of(existingEstimate()));
    givenSaveReturnsArgument();
  }

  private CostEstimate savedEstimate() {
    ArgumentCaptor<CostEstimate> captor = ArgumentCaptor.forClass(CostEstimate.class);
    verify(costEstimateRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private CostEstimated publishedEvent() {
    ArgumentCaptor<CostEstimated> captor = ArgumentCaptor.forClass(CostEstimated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(costEstimateRepository, never()).saveAndFlush(any());
    verify(costEstimateRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Nested
  @DisplayName("初めての見積もり（基本フロー2〜5）")
  class FirstEstimation {

    @Test
    @DisplayName("見積りのない要求項目を見積もったとき、採番したIDで要求項目ID・実装コスト・維持コスト・単位・操作者・Clockの見積もり日時の見積りを保存し、保存した見積りを返す（BUC-PR-02 制約2）")
    void shouldSaveNewEstimate() {
      givenFirstEstimation();

      CostEstimate result = service.execute(command());

      CostEstimate saved = savedEstimate();
      assertThat(saved.getId()).isEqualTo(NEW_COST_ID);
      assertThat(saved.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(saved.getImplementationCost()).isEqualTo(5);
      assertThat(saved.getMaintenanceCost()).isEqualTo(3);
      assertThat(saved.getCostUnit()).isEqualTo(CostUnit.STORY_POINT);
      assertThat(saved.getEstimatedBy()).isEqualTo(ACTOR_ID);
      assertThat(saved.getEstimatedAt()).isEqualTo(FIXED_TIME);
      assertThat(result).isSameAs(saved);
    }

    @Test
    @DisplayName("維持コストを省略したコマンドでも見積もれ、維持コストはnullで保存する（M3）")
    void shouldSaveWithoutMaintenanceCost() {
      givenFirstEstimation();

      service.execute(command(5, null, CostUnit.PERSON_DAY));

      CostEstimate saved = savedEstimate();
      assertThat(saved.getImplementationCost()).isEqualTo(5);
      assertThat(saved.getMaintenanceCost()).isNull();
      assertThat(saved.getCostUnit()).isEqualTo(CostUnit.PERSON_DAY);
    }

    @Test
    @DisplayName("Clockの時刻がナノ秒を含むとき、保存する見積もり日時はマイクロ秒に切り捨てた値になる（#1287）")
    void shouldTruncateEstimatedAtToMicros() {
      givenFirstEstimation();

      service.execute(command());

      assertThat(savedEstimate().getEstimatedAt())
          .isEqualTo(FIXED_TIME)
          .isNotEqualTo(FIXED_TIME_WITH_NANOS);
    }

    @Test
    @DisplayName("権限は要求項目の所属チームIDと操作者で、チームの開発者であるかだけで判定し、POも許す判定は使わない（ACT-04、M2）")
    void shouldCheckDeveloperOfTeamOnly() {
      givenFirstEstimation();

      service.execute(command());

      verify(backlogItemQuery).findScrumTeamId(BACKLOG_ITEM_ID);
      verify(priorityDecisionRoleCheck).isDeveloperOfTeam(SCRUM_TEAM_ID, ACTOR_ID);
      verifyNoMoreInteractions(priorityDecisionRoleCheck);
    }

    @Test
    @DisplayName("見積もったとき、保存の後にCostEstimated（EVT-PR-006）を1回だけ発行する（後置条件）")
    void shouldPublishAfterSave() {
      givenFirstEstimation();

      service.execute(command());

      InOrder order = inOrder(costEstimateRepository, eventPublisher);
      order.verify(costEstimateRepository).saveAndFlush(any(CostEstimate.class));
      order.verify(eventPublisher).publishEvent(any(CostEstimated.class));
      verify(eventPublisher).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("CostEstimatedは、見積りID・要求項目ID・実装コスト・維持コスト・単位・見積もり者（操作者）・見積もり日時（切り捨てたClockの時刻）を持つ（EVT-PR-006、M5・M8）")
    void shouldPublishEventValues() {
      givenFirstEstimation();

      service.execute(command());

      CostEstimated event = publishedEvent();
      assertThat(event.costId()).isEqualTo(NEW_COST_ID);
      assertThat(event.backlogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(event.implementationCost()).isEqualTo(5);
      assertThat(event.maintenanceCost()).isEqualTo(3);
      assertThat(event.costUnit()).isEqualTo(CostUnit.STORY_POINT);
      assertThat(event.estimatedBy()).isEqualTo(ACTOR_ID);
      assertThat(event.estimatedAt()).isEqualTo(FIXED_TIME);
    }

    @Test
    @DisplayName("イベントは保存したエンティティ（saveAndFlushの戻り値）の値から作る")
    void shouldPublishFromSavedEntity() {
      givenBacklogItemInTeam();
      givenActorIsDeveloperOfTeam(true);
      when(costEstimateRepository.findByBacklogItemId(BACKLOG_ITEM_ID)).thenReturn(Optional.empty());
      when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_COST_ID);
      CostEstimate persisted = existingEstimate();
      when(costEstimateRepository.saveAndFlush(any(CostEstimate.class))).thenReturn(persisted);

      CostEstimate result = service.execute(command());

      assertThat(result).isSameAs(persisted);
      CostEstimated event = publishedEvent();
      assertThat(event.costId()).isEqualTo(EXISTING_COST_ID);
      assertThat(event.implementationCost()).isEqualTo(13);
      assertThat(event.maintenanceCost()).isEqualTo(8);
      assertThat(event.costUnit()).isEqualTo(CostUnit.PERSON_DAY);
      assertThat(event.estimatedBy()).isEqualTo(PREVIOUS_ESTIMATOR);
      assertThat(event.estimatedAt()).isEqualTo(PREVIOUS_AT);
    }
  }

  @Nested
  @DisplayName("見積もり直し（INF-PR-05 見積もり済み → 見積もり済み、BUC-PR-02 アクティビティ6、M6・M10）")
  class Reestimation {

    @Test
    @DisplayName("見積もり済みの要求項目を見積もり直したとき、同じ見積り（同じID）を新しい実装コスト・維持コスト・単位・操作者・Clockの見積もり日時で保存し、IDを採番しない（409にしない）")
    void shouldUpdateExistingEstimate() {
      givenReestimation();

      CostEstimate result = service.execute(command());

      CostEstimate saved = savedEstimate();
      assertThat(saved.getId()).isEqualTo(EXISTING_COST_ID);
      assertThat(saved.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(saved.getImplementationCost()).isEqualTo(5);
      assertThat(saved.getMaintenanceCost()).isEqualTo(3);
      assertThat(saved.getCostUnit()).isEqualTo(CostUnit.STORY_POINT);
      assertThat(saved.getEstimatedBy()).isEqualTo(ACTOR_ID);
      assertThat(saved.getEstimatedAt()).isEqualTo(FIXED_TIME);
      assertThat(saved.getCreatedAt()).isEqualTo(PREVIOUS_AT);
      assertThat(result).isSameAs(saved);
      verifyNoInteractions(snowflakeIdGenerator);
    }

    @Test
    @DisplayName("維持コストを省略して見積もり直したとき、前回の値を残さずnullで保存する（PUTの置き換え、計画の設計判断）")
    void shouldClearOmittedMaintenanceCostOnReestimation() {
      givenReestimation();

      service.execute(command(5, null, CostUnit.PERSON_DAY));

      assertThat(savedEstimate().getMaintenanceCost()).isNull();
    }

    @Test
    @DisplayName("見積もり直したとき、既存の見積りIDと新しい値を持つCostEstimatedを1回だけ発行する")
    void shouldPublishWithExistingCostId() {
      givenReestimation();

      service.execute(command());

      CostEstimated event = publishedEvent();
      assertThat(event.costId()).isEqualTo(EXISTING_COST_ID);
      assertThat(event.implementationCost()).isEqualTo(5);
      assertThat(event.costUnit()).isEqualTo(CostUnit.STORY_POINT);
      assertThat(event.estimatedBy()).isEqualTo(ACTOR_ID);
      assertThat(event.estimatedAt()).isEqualTo(FIXED_TIME);
    }

    @Test
    @DisplayName("前回と同じ値で見積もり直したときも、見積もり者・見積もり日時を更新して保存し、イベントを発行する（#1020 D8・#1021 D10と同じ扱い）")
    void shouldSaveAndPublishEvenWhenValuesUnchanged() {
      givenReestimation();

      service.execute(command(13, 8, CostUnit.PERSON_DAY));

      CostEstimate saved = savedEstimate();
      assertThat(saved.getImplementationCost()).isEqualTo(13);
      assertThat(saved.getEstimatedBy()).isEqualTo(ACTOR_ID);
      assertThat(saved.getEstimatedAt()).isEqualTo(FIXED_TIME);
      assertThat(publishedEvent().estimatedBy()).isEqualTo(ACTOR_ID);
    }
  }

  @Nested
  @DisplayName("前置条件と権限（404 → 403）")
  class PreconditionAndPermission {

    @Test
    @DisplayName("要求項目が存在しないとき、EntityNotFoundException（404）となり、メッセージは既存の要求項目なしと同じ書式で、権限の判定・保存・発行をしない（前置条件）")
    void shouldRejectMissingBacklogItem() {
      when(backlogItemQuery.findScrumTeamId(BACKLOG_ITEM_ID)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> service.execute(command()))
          .isInstanceOf(EntityNotFoundException.class)
          .hasMessage("Backlog item not found: " + BACKLOG_ITEM_ID.value());
      verifyNoInteractions(priorityDecisionRoleCheck);
      assertNothingSavedOrPublished();
    }

    @Test
    @DisplayName("操作者が所属チームの開発者でない（PO・SM・チーム外の従業員）とき、PriorityDecisionPermissionDeniedException（403）となり、メッセージに操作名と所属チームを含め、保存・発行をしない（ACT-04、M2）")
    void shouldRejectNonDevelopers() {
      givenBacklogItemInTeam();
      givenActorIsDeveloperOfTeam(false);
      lenient()
          .when(costEstimateRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
          .thenReturn(Optional.of(existingEstimate()));

      assertThatThrownBy(() -> service.execute(command()))
          .isInstanceOf(PriorityDecisionPermissionDeniedException.class)
          .hasMessageContaining("estimate cost")
          .hasMessageContaining("team " + SCRUM_TEAM_ID.value());
      assertNothingSavedOrPublished();
    }
  }

  @Nested
  @DisplayName("同時の見積もり（409）")
  class Concurrency {

    @Test
    @DisplayName("保存時にversionの競合（OptimisticLockingFailureException）が起きたとき、CostEstimateConflictExceptionに変換し、ORMのメッセージや他の操作の文言を含めず、イベントを発行しない")
    void shouldConvertOptimisticLockFailure() {
      givenBacklogItemInTeam();
      givenActorIsDeveloperOfTeam(true);
      when(costEstimateRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
          .thenReturn(Optional.of(existingEstimate()));
      when(costEstimateRepository.saveAndFlush(any(CostEstimate.class)))
          .thenThrow(
              new OptimisticLockingFailureException(
                  "Row was updated or deleted by another transaction: secret_detail"));

      assertThatThrownBy(() -> service.execute(command()))
          .isInstanceOf(CostEstimateConflictException.class)
          .satisfies(
              e ->
                  assertThat(e.getMessage())
                      .doesNotContainIgnoringCase("secret_detail")
                      .doesNotContainIgnoringCase("another transaction")
                      .doesNotContainIgnoringCase("evaluation criteria")
                      .doesNotContainIgnoringCase("value score")
                      .doesNotContainIgnoringCase("kano")
                      .doesNotContainIgnoringCase("risk"));
      verifyNoInteractions(eventPublisher);
    }

    @Test
    @DisplayName("初めての見積もりが同時に行われ一意制約に違反したとき（DataIntegrityViolationException）、CostEstimateConflictExceptionに変換し、DBのメッセージを含めず、イベントを発行しない")
    void shouldConvertUniqueViolation() {
      givenBacklogItemInTeam();
      givenActorIsDeveloperOfTeam(true);
      when(costEstimateRepository.findByBacklogItemId(BACKLOG_ITEM_ID)).thenReturn(Optional.empty());
      when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_COST_ID);
      when(costEstimateRepository.saveAndFlush(any(CostEstimate.class)))
          .thenThrow(
              new DataIntegrityViolationException(
                  "duplicate key value violates unique constraint uk_cost_estimates_backlog_item"));

      assertThatThrownBy(() -> service.execute(command()))
          .isInstanceOf(CostEstimateConflictException.class)
          .satisfies(
              e ->
                  assertThat(e.getMessage())
                      .doesNotContainIgnoringCase("duplicate key")
                      .doesNotContainIgnoringCase("uk_cost_estimates_backlog_item")
                      .doesNotContainIgnoringCase("evaluation criteria")
                      .doesNotContainIgnoringCase("value score")
                      .doesNotContainIgnoringCase("kano")
                      .doesNotContainIgnoringCase("risk"));
      verifyNoInteractions(eventPublisher);
    }
  }
}
