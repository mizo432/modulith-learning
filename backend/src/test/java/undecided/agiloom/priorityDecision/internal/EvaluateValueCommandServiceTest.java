package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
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
import undecided.agiloom.priorityDecision.spi.PriorityDecisionBacklogItemQuery;
import undecided.agiloom.priorityDecision.spi.PriorityDecisionRoleCheck;
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.agiloom.priorityDecision.spi.PriorityScoreStatus;
import undecided.agiloom.priorityDecision.spi.ValueEvaluated;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 価値評価コマンドサービスの単体テスト（UC-PR-004 価値を評価する）。
 *
 * <p>判定は要求項目があること（404、前置条件）→ 要求項目の所属チームの PO であること（403、ACT-02・EVT-PR-003 権限要件）→ 価値スコアの
 * 範囲（400、制約1・代替フロー3a）の順（docs/plans/issue-1019-plan.md D2）。要求項目（バックログアイテム）は requirementBacklog の
 * 管理対象のため、spi のポート（{@link PriorityDecisionBacklogItemQuery}）で所属チームを照会する（D3）。スコアがなければ新しく作り、
 * あれば同じスコアを更新する（INF-PR-02 単一性、D9）。保存の後に EVT-PR-003（{@link ValueEvaluated}）を 1 回だけ発行し、拒否したとき
 * は保存も発行もしない。同時の評価による version の競合と一意制約違反は {@link PriorityScoreConflictException} に変換する（D7）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("価値評価コマンドサービスの単体テスト（UC-PR-004）")
class EvaluateValueCommandServiceTest {

  // 要求項目 ID・チーム ID・操作者・前回の評価者・スコア ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId BACKLOG_ITEM_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId SCRUM_TEAM_ID = SnowflakeId.of(2001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId PREVIOUS_EVALUATOR = SnowflakeId.of(8001L);
  private static final SnowflakeId NEW_SCORE_ID = SnowflakeId.of(9301L);
  private static final SnowflakeId EXISTING_SCORE_ID = SnowflakeId.of(9101L);
  private static final LocalDateTime PREVIOUS_AT = LocalDateTime.of(2026, 12, 16, 10, 30);

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 20, 15, 45);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private PriorityScoreRepository priorityScoreRepository;
  @Mock private PriorityDecisionBacklogItemQuery backlogItemQuery;
  @Mock private PriorityDecisionRoleCheck priorityDecisionRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private EvaluateValueCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new EvaluateValueCommandService(
            priorityScoreRepository,
            backlogItemQuery,
            priorityDecisionRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private static EvaluateValueCommand command(int valueScore) {
    return new EvaluateValueCommand(BACKLOG_ITEM_ID, valueScore, ACTOR_ID);
  }

  /** 前回の評価（価値スコア 7、評価者・評価日時は今回と別）。 */
  private static PriorityScore existingScore() {
    return PriorityScore.evaluate(
        EXISTING_SCORE_ID, BACKLOG_ITEM_ID, 7, PREVIOUS_EVALUATOR, PREVIOUS_AT);
  }

  private void givenBacklogItemInTeam() {
    when(backlogItemQuery.findScrumTeamId(BACKLOG_ITEM_ID)).thenReturn(Optional.of(SCRUM_TEAM_ID));
  }

  private void givenActorIsProductOwnerOfTeam(boolean productOwner) {
    when(priorityDecisionRoleCheck.isProductOwnerOfTeam(SCRUM_TEAM_ID, ACTOR_ID))
        .thenReturn(productOwner);
  }

  private void givenSaveReturnsArgument() {
    when(priorityScoreRepository.saveAndFlush(any(PriorityScore.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  /** スコアのない要求項目を、所属チームの PO が評価できる状態にする。 */
  private void givenFirstEvaluation() {
    givenBacklogItemInTeam();
    givenActorIsProductOwnerOfTeam(true);
    when(priorityScoreRepository.findByBacklogItemId(BACKLOG_ITEM_ID)).thenReturn(Optional.empty());
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_SCORE_ID);
    givenSaveReturnsArgument();
  }

  /** 評価済み（価値スコア 7）の要求項目を、所属チームの PO が評価し直せる状態にする。 */
  private void givenReevaluation() {
    givenBacklogItemInTeam();
    givenActorIsProductOwnerOfTeam(true);
    when(priorityScoreRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
        .thenReturn(Optional.of(existingScore()));
    givenSaveReturnsArgument();
  }

  /** 範囲の検査を権限・存在の確認の前後どちらで行っても、拒否されることだけを確かめるための用意。 */
  private void givenLenientEvaluable() {
    givenBacklogItemInTeam();
    givenActorIsProductOwnerOfTeam(true);
    lenient()
        .when(priorityScoreRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
        .thenReturn(Optional.empty());
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_SCORE_ID);
  }

  private PriorityScore savedScore() {
    ArgumentCaptor<PriorityScore> captor = ArgumentCaptor.forClass(PriorityScore.class);
    verify(priorityScoreRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private ValueEvaluated publishedEvent() {
    ArgumentCaptor<ValueEvaluated> captor = ArgumentCaptor.forClass(ValueEvaluated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(priorityScoreRepository, never()).saveAndFlush(any());
    verify(priorityScoreRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Nested
  @DisplayName("初めての評価（基本フロー3〜5、INF-PR-02 未評価→評価中）")
  class FirstEvaluation {

    @Test
    @DisplayName("スコアのない要求項目を評価したとき、採番したIDで要求項目ID・価値スコア・評価中・操作者・Clockの評価日時のスコアを保存し、保存したスコアを返す（BUC-PR-02 制約2）")
    void shouldSaveNewScore() {
      givenFirstEvaluation();

      PriorityScore result = service.execute(command(7));

      PriorityScore saved = savedScore();
      assertThat(saved.getId()).isEqualTo(NEW_SCORE_ID);
      assertThat(saved.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(saved.getValueScore()).isEqualTo(7);
      assertThat(saved.getStatus()).isEqualTo(PriorityScoreStatus.EVALUATING);
      assertThat(saved.getEvaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(saved.getEvaluatedAt()).isEqualTo(FIXED_TIME);
      assertThat(result).isSameAs(saved);
    }

    @Test
    @DisplayName("価値スコアが下限・上限ちょうどのとき、評価して保存できる（境界値、制約1）")
    void shouldAcceptBoundaries() {
      givenFirstEvaluation();

      service.execute(command(PriorityScore.VALUE_SCORE_MIN));
      service.execute(command(PriorityScore.VALUE_SCORE_MAX));

      ArgumentCaptor<PriorityScore> captor = ArgumentCaptor.forClass(PriorityScore.class);
      verify(priorityScoreRepository, times(2)).saveAndFlush(captor.capture());
      assertThat(captor.getAllValues())
          .extracting(PriorityScore::getValueScore)
          .containsExactly(PriorityScore.VALUE_SCORE_MIN, PriorityScore.VALUE_SCORE_MAX);
    }

    @Test
    @DisplayName("権限は要求項目の所属チームIDと操作者で、チームのPOであるかによって判定する（ACT-02、EVT-PR-003 権限要件、D4）")
    void shouldCheckProductOwnerOfTeam() {
      givenFirstEvaluation();

      service.execute(command(7));

      verify(backlogItemQuery).findScrumTeamId(BACKLOG_ITEM_ID);
      verify(priorityDecisionRoleCheck).isProductOwnerOfTeam(SCRUM_TEAM_ID, ACTOR_ID);
    }

    @Test
    @DisplayName("評価したとき、保存の後にValueEvaluated（EVT-PR-003）を1回だけ発行する（後置条件）")
    void shouldPublishAfterSave() {
      givenFirstEvaluation();

      service.execute(command(7));

      InOrder order = inOrder(priorityScoreRepository, eventPublisher);
      order.verify(priorityScoreRepository).saveAndFlush(any(PriorityScore.class));
      order.verify(eventPublisher).publishEvent(any(ValueEvaluated.class));
      verify(eventPublisher).publishEvent(any(Object.class));
    }

    @Test
    @DisplayName("ValueEvaluatedは、スコアID・要求項目ID・価値スコア・評価者（操作者）・評価日時（Clockの時刻）を持つ（EVT-PR-003）")
    void shouldPublishEventValues() {
      givenFirstEvaluation();

      service.execute(command(7));

      ValueEvaluated event = publishedEvent();
      assertThat(event.scoreId()).isEqualTo(NEW_SCORE_ID);
      assertThat(event.backlogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(event.valueScore()).isEqualTo(7);
      assertThat(event.evaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(event.evaluatedAt()).isEqualTo(FIXED_TIME);
    }
  }

  @Nested
  @DisplayName("評価し直し（BUC-PR-02 アクティビティ6、INF-PR-02 単一性、D9）")
  class Reevaluation {

    @Test
    @DisplayName("評価済みの要求項目を評価し直したとき、同じスコア（同じID）を新しい価値スコア・操作者・Clockの評価日時で保存し、IDを採番しない")
    void shouldUpdateExistingScore() {
      givenReevaluation();

      PriorityScore result = service.execute(command(3));

      PriorityScore saved = savedScore();
      assertThat(saved.getId()).isEqualTo(EXISTING_SCORE_ID);
      assertThat(saved.getBacklogItemId()).isEqualTo(BACKLOG_ITEM_ID);
      assertThat(saved.getValueScore()).isEqualTo(3);
      assertThat(saved.getEvaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(saved.getEvaluatedAt()).isEqualTo(FIXED_TIME);
      assertThat(saved.getCreatedAt()).isEqualTo(PREVIOUS_AT);
      assertThat(result).isSameAs(saved);
      verifyNoInteractions(snowflakeIdGenerator);
    }

    @Test
    @DisplayName("評価し直したとき、既存のスコアIDと新しい価値スコアを持つValueEvaluatedを1回だけ発行する")
    void shouldPublishWithExistingScoreId() {
      givenReevaluation();

      service.execute(command(3));

      ValueEvaluated event = publishedEvent();
      assertThat(event.scoreId()).isEqualTo(EXISTING_SCORE_ID);
      assertThat(event.valueScore()).isEqualTo(3);
      assertThat(event.evaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(event.evaluatedAt()).isEqualTo(FIXED_TIME);
    }

    @Test
    @DisplayName("前回と同じ価値スコアで評価し直したときも、評価者・評価日時を更新して保存し、イベントを発行する（D9）")
    void shouldSaveAndPublishEvenWhenValueUnchanged() {
      givenReevaluation();

      service.execute(command(7));

      PriorityScore saved = savedScore();
      assertThat(saved.getValueScore()).isEqualTo(7);
      assertThat(saved.getEvaluatedBy()).isEqualTo(ACTOR_ID);
      assertThat(saved.getEvaluatedAt()).isEqualTo(FIXED_TIME);
      assertThat(publishedEvent().evaluatedBy()).isEqualTo(ACTOR_ID);
    }
  }

  @Nested
  @DisplayName("前置条件と権限（404 → 403、D2）")
  class PreconditionAndPermission {

    @Test
    @DisplayName("要求項目が存在しないとき、EntityNotFoundException（404）となり、メッセージに要求項目IDを含み、権限の判定・保存・発行をしない（前置条件）")
    void shouldRejectMissingBacklogItem() {
      when(backlogItemQuery.findScrumTeamId(BACKLOG_ITEM_ID)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> service.execute(command(7)))
          .isInstanceOf(EntityNotFoundException.class)
          .hasMessageContaining(String.valueOf(BACKLOG_ITEM_ID.value()));
      verifyNoInteractions(priorityDecisionRoleCheck);
      assertNothingSavedOrPublished();
    }

    @Test
    @DisplayName("操作者が所属チームのPOでないとき、PriorityDecisionPermissionDeniedException（403）となり、保存・発行をしない")
    void shouldRejectNonProductOwner() {
      givenBacklogItemInTeam();
      givenActorIsProductOwnerOfTeam(false);
      lenient()
          .when(priorityScoreRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
          .thenReturn(Optional.of(existingScore()));

      assertThatThrownBy(() -> service.execute(command(7)))
          .isInstanceOf(PriorityDecisionPermissionDeniedException.class);
      assertNothingSavedOrPublished();
    }

    @Test
    @DisplayName("要求項目がないとき、価値スコアが範囲外でも404を優先する（判定順: 404 → 400）")
    void shouldReportNotFoundBeforeRange() {
      when(backlogItemQuery.findScrumTeamId(BACKLOG_ITEM_ID)).thenReturn(Optional.empty());

      assertThatThrownBy(() -> service.execute(command(PriorityScore.VALUE_SCORE_MAX + 1)))
          .isInstanceOf(EntityNotFoundException.class);
      assertNothingSavedOrPublished();
    }

    @Test
    @DisplayName("POでないとき、価値スコアが範囲外でも403を優先する（判定順: 403 → 400、権限のない操作者に入力の検証結果を返さない）")
    void shouldReportPermissionBeforeRange() {
      givenBacklogItemInTeam();
      givenActorIsProductOwnerOfTeam(false);

      assertThatThrownBy(() -> service.execute(command(PriorityScore.VALUE_SCORE_MIN - 1)))
          .isInstanceOf(PriorityDecisionPermissionDeniedException.class);
      assertNothingSavedOrPublished();
    }
  }

  @Nested
  @DisplayName("価値スコアの範囲（400、制約1・代替フロー3a）")
  class Range {

    @Test
    @DisplayName("初めての評価で価値スコアが下限より1小さい・上限より1大きいとき、IllegalArgumentExceptionとなり保存・発行をしない")
    void shouldRejectOutOfRangeOnFirstEvaluation() {
      givenLenientEvaluable();

      assertThatThrownBy(() -> service.execute(command(PriorityScore.VALUE_SCORE_MIN - 1)))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> service.execute(command(PriorityScore.VALUE_SCORE_MAX + 1)))
          .isInstanceOf(IllegalArgumentException.class);
      assertNothingSavedOrPublished();
    }

    @Test
    @DisplayName("評価し直しで価値スコアが範囲外のとき、IllegalArgumentExceptionとなり保存・発行をしない")
    void shouldRejectOutOfRangeOnReevaluation() {
      givenBacklogItemInTeam();
      givenActorIsProductOwnerOfTeam(true);
      lenient()
          .when(priorityScoreRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
          .thenReturn(Optional.of(existingScore()));

      assertThatThrownBy(() -> service.execute(command(PriorityScore.VALUE_SCORE_MAX + 1)))
          .isInstanceOf(IllegalArgumentException.class);
      assertNothingSavedOrPublished();
    }
  }

  @Nested
  @DisplayName("同時の評価（409、D7）")
  class Concurrency {

    @Test
    @DisplayName("保存時にversionの競合（OptimisticLockingFailureException）が起きたとき、PriorityScoreConflictExceptionに変換し、ORMのメッセージを含めず、イベントを発行しない")
    void shouldConvertOptimisticLockFailure() {
      givenBacklogItemInTeam();
      givenActorIsProductOwnerOfTeam(true);
      when(priorityScoreRepository.findByBacklogItemId(BACKLOG_ITEM_ID))
          .thenReturn(Optional.of(existingScore()));
      when(priorityScoreRepository.saveAndFlush(any(PriorityScore.class)))
          .thenThrow(
              new OptimisticLockingFailureException(
                  "Row was updated or deleted by another transaction: secret_detail"));

      assertThatThrownBy(() -> service.execute(command(3)))
          .isInstanceOf(PriorityScoreConflictException.class)
          .satisfies(
              e ->
                  assertThat(e.getMessage())
                      .doesNotContainIgnoringCase("secret_detail")
                      .doesNotContainIgnoringCase("another transaction")
                      .doesNotContainIgnoringCase("evaluation criteria"));
      verifyNoInteractions(eventPublisher);
    }

    @Test
    @DisplayName("初めての評価が同時に行われ一意制約に違反したとき（DataIntegrityViolationException）、PriorityScoreConflictExceptionに変換し、DBのメッセージを含めず、イベントを発行しない")
    void shouldConvertUniqueViolation() {
      givenBacklogItemInTeam();
      givenActorIsProductOwnerOfTeam(true);
      when(priorityScoreRepository.findByBacklogItemId(BACKLOG_ITEM_ID)).thenReturn(Optional.empty());
      when(snowflakeIdGenerator.nextIdValue()).thenReturn(NEW_SCORE_ID);
      when(priorityScoreRepository.saveAndFlush(any(PriorityScore.class)))
          .thenThrow(
              new DataIntegrityViolationException(
                  "duplicate key value violates unique constraint uk_priority_scores_backlog_item"));

      assertThatThrownBy(() -> service.execute(command(7)))
          .isInstanceOf(PriorityScoreConflictException.class)
          .satisfies(
              e ->
                  assertThat(e.getMessage())
                      .doesNotContainIgnoringCase("duplicate key")
                      .doesNotContainIgnoringCase("uk_priority_scores_backlog_item")
                      .doesNotContainIgnoringCase("evaluation criteria"));
      verifyNoInteractions(eventPublisher);
    }
  }
}
