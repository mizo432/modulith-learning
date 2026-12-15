package undecided.agiloom.releaseManagement.internal;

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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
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
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.agiloom.releaseManagement.spi.ImprovementActionStatus;
import undecided.agiloom.releaseManagement.spi.ImprovementActionUpdated;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprint;
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprintQuery;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション更新コマンドサービスの単体テスト（UC-AD-020）。
 *
 * <p>判定の順序は レトロスペクティブの存在（404）→ スプリントの存在（404）→ 権限（403、SM または開発者、BUC-AD-08 制約2）→
 * レトロスペクティブに属する改善アクションの存在（404）→ 終端状態・状態遷移（409）／進捗の規則（400）とする
 * （docs/plans/issue-793-plan.md）。権限のない操作者に改善アクションの有無を明かさない。保存の後に EVT-AD-013
 * （{@link ImprovementActionUpdated}）を 1 回だけ発行し、拒否した場合は保存もイベント発行もしないことを確かめる。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("改善アクション更新コマンドサービスの単体テスト（UC-AD-020）")
class UpdateImprovementActionCommandServiceTest {

  // レトロスペクティブ・スプリント・プロダクト・記録者・操作者・改善アクションの ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RETROSPECTIVE_ID = SnowflakeId.of(9601L);
  private static final SnowflakeId OTHER_RETROSPECTIVE_ID = SnowflakeId.of(9602L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId RETROSPECTIVE_AUTHOR_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId ACTION_CREATED_BY = SnowflakeId.of(8004L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId IMPROVEMENT_ACTION_ID = SnowflakeId.of(9701L);

  private static final String NAME = "レビュー担当の輪番制";
  private static final String CONTENT = "毎朝のデイリースクラムでレビュー担当を1人決める";
  private static final String ASSIGNEE = "山田太郎";
  private static final LocalDate DUE_DATE = LocalDate.of(2027, 1, 15);
  private static final LocalDateTime ACTION_CREATED_AT = LocalDateTime.of(2026, 12, 15, 10, 30);

  private static final String PROGRESS = "初週は3日だけ輪番が回った";

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 20, 9, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private RetrospectiveRepository retrospectiveRepository;
  @Mock private RetrospectiveTargetSprintQuery retrospectiveTargetSprintQuery;
  @Mock private ImprovementActionRepository improvementActionRepository;
  @Mock private ReleasePlanningRoleCheck releasePlanningRoleCheck;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateImprovementActionCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new UpdateImprovementActionCommandService(
            retrospectiveRepository,
            retrospectiveTargetSprintQuery,
            improvementActionRepository,
            releasePlanningRoleCheck,
            eventPublisher,
            FIXED_CLOCK);
  }

  private static UpdateImprovementActionCommand command(
      String progress, ImprovementActionStatus status) {
    return new UpdateImprovementActionCommand(
        RETROSPECTIVE_ID, IMPROVEMENT_ACTION_ID, progress, status, ACTOR_ID);
  }

  private static UpdateImprovementActionCommand command() {
    return command(PROGRESS, ImprovementActionStatus.IN_PROGRESS);
  }

  /** 対象スプリント（SPRINT_ID）のレトロスペクティブ。記録者は操作者と別の従業員にする。 */
  private static Retrospective retrospective() {
    return Retrospective.record(
        RETROSPECTIVE_ID,
        SPRINT_ID,
        LocalDateTime.of(2026, 12, 14, 15, 0),
        null,
        null,
        "レビュー担当を毎朝決める",
        null,
        RETROSPECTIVE_AUTHOR_ID,
        LocalDateTime.of(2026, 12, 14, 16, 0));
  }

  private static ImprovementAction actionOf(SnowflakeId retrospectiveId) {
    return ImprovementAction.record(
        IMPROVEMENT_ACTION_ID,
        retrospectiveId,
        NAME,
        CONTENT,
        ASSIGNEE,
        DUE_DATE,
        ACTION_CREATED_BY,
        ACTION_CREATED_AT);
  }

  /** 未着手の改善アクション（記録したときのまま）。 */
  private static ImprovementAction notStartedAction() {
    return actionOf(RETROSPECTIVE_ID);
  }

  /** 指定した状態の改善アクション。前提の状態を作るためだけに、フィールドを直接設定する。 */
  private static ImprovementAction actionIn(ImprovementActionStatus status) {
    ImprovementAction action = notStartedAction();
    ReflectionTestUtils.setField(action, "status", status);
    return action;
  }

  private void givenRetrospectiveExists() {
    when(retrospectiveRepository.findById(RETROSPECTIVE_ID))
        .thenReturn(Optional.of(retrospective()));
  }

  private void givenSprintExists() {
    when(retrospectiveTargetSprintQuery.findById(SPRINT_ID))
        .thenReturn(Optional.of(new RetrospectiveTargetSprint(SPRINT_ID, PRODUCT_ID)));
  }

  private void givenActorAllowed(boolean allowed) {
    when(releasePlanningRoleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(allowed);
  }

  private void givenAction(@Nullable ImprovementAction action) {
    when(improvementActionRepository.findByIdAndRetrospectiveId(
            IMPROVEMENT_ACTION_ID, RETROSPECTIVE_ID))
        .thenReturn(Optional.ofNullable(action));
  }

  private void givenSaveSucceeds() {
    when(improvementActionRepository.saveAndFlush(any(ImprovementAction.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  private void givenPermitted() {
    givenRetrospectiveExists();
    givenSprintExists();
    givenActorAllowed(true);
  }

  private void givenUpdatable(ImprovementAction action) {
    givenPermitted();
    givenAction(action);
    givenSaveSucceeds();
  }

  private void givenUpdatable() {
    givenUpdatable(notStartedAction());
  }

  private ImprovementAction savedAction() {
    ArgumentCaptor<ImprovementAction> captor = ArgumentCaptor.forClass(ImprovementAction.class);
    verify(improvementActionRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private ImprovementActionUpdated publishedEvent() {
    ArgumentCaptor<ImprovementActionUpdated> captor =
        ArgumentCaptor.forClass(ImprovementActionUpdated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(improvementActionRepository, never()).saveAndFlush(any());
    verify(improvementActionRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  private void assertActionNotLookedUp() {
    verify(improvementActionRepository, never()).findByIdAndRetrospectiveId(any(), any());
    verify(improvementActionRepository, never()).findById(any());
  }

  /** 値が記録したときのまま（進捗なし・更新日時は作成日時）で、状態が指定の値であることを確かめる。 */
  private static void assertActionUnchanged(
      ImprovementAction action, ImprovementActionStatus status) {
    assertThat(action.getProgress()).isNull();
    assertThat(action.getStatus()).isEqualTo(status);
    assertThat(action.getUpdatedAt()).isEqualTo(ACTION_CREATED_AT);
  }

  // ---- 正常系（基本フロー4〜6、後置条件） ----

  @Test
  @DisplayName("SMまたは開発者が更新したとき、レトロスペクティブに属する改善アクションの進捗・状態をClockの時刻で更新して保存し、改善アクションIDを返す（基本フロー4〜6）")
  void shouldSaveUpdatedAction() {
    givenUpdatable();

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(IMPROVEMENT_ACTION_ID);
    ImprovementAction saved = savedAction();
    assertThat(saved.getId()).isEqualTo(IMPROVEMENT_ACTION_ID);
    assertThat(saved.getProgress()).isEqualTo(PROGRESS);
    assertThat(saved.getStatus()).isEqualTo(ImprovementActionStatus.IN_PROGRESS);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("更新しても、レトロスペクティブID・アクション名・内容・担当者・期限・作成者（操作者で上書きしない）・作成日時は変わらない（P4・P6）")
  void shouldKeepNonEditableFields() {
    givenUpdatable();

    service.execute(command());

    ImprovementAction saved = savedAction();
    assertThat(saved.getRetrospectiveId()).isEqualTo(RETROSPECTIVE_ID);
    assertThat(saved.getName()).isEqualTo(NAME);
    assertThat(saved.getContent()).isEqualTo(CONTENT);
    assertThat(saved.getAssignee()).isEqualTo(ASSIGNEE);
    assertThat(saved.getDueDate()).isEqualTo(DUE_DATE);
    assertThat(saved.getCreatedBy()).isEqualTo(ACTION_CREATED_BY);
    assertThat(saved.getCreatedAt()).isEqualTo(ACTION_CREATED_AT);
  }

  @Test
  @DisplayName("終端状態でなければ、状態を変えずに進捗だけを修正できる（P3）")
  void shouldUpdateProgressOnly() {
    givenUpdatable(actionIn(ImprovementActionStatus.COMPLETED));

    service.execute(command(PROGRESS, ImprovementActionStatus.COMPLETED));

    ImprovementAction saved = savedAction();
    assertThat(saved.getStatus()).isEqualTo(ImprovementActionStatus.COMPLETED);
    assertThat(saved.getProgress()).isEqualTo(PROGRESS);
  }

  @Test
  @DisplayName("権限は、レトロスペクティブのスプリントが属するプロダクトIDと操作者で、SMまたは開発者かどうかを判定する（BUC-AD-08 制約2、POを含めない）")
  void shouldCheckScrumMasterOrDeveloperWithSprintProductId() {
    givenUpdatable();

    service.execute(command());

    verify(releasePlanningRoleCheck).isScrumMasterOrDeveloper(PRODUCT_ID, ACTOR_ID);
    verify(releasePlanningRoleCheck, never()).isProductOwner(any(), any());
    verify(releasePlanningRoleCheck, never()).isProductOwnerOrDeveloper(any(), any());
  }

  @Test
  @DisplayName("改善アクションは、改善アクションIDとパスのレトロスペクティブIDの組で取得する（別のレトロスペクティブの改善アクションを更新しない）")
  void shouldLookUpActionByIdAndRetrospectiveId() {
    givenUpdatable();

    service.execute(command());

    verify(improvementActionRepository)
        .findByIdAndRetrospectiveId(IMPROVEMENT_ACTION_ID, RETROSPECTIVE_ID);
  }

  @Test
  @DisplayName("更新したとき、保存の後にImprovementActionUpdated（EVT-AD-013）を1回だけ発行する（後置条件）")
  void shouldPublishUpdatedAfterSave() {
    givenUpdatable();

    service.execute(command());

    InOrder order = inOrder(improvementActionRepository, eventPublisher);
    order.verify(improvementActionRepository).saveAndFlush(any(ImprovementAction.class));
    order.verify(eventPublisher).publishEvent(any(ImprovementActionUpdated.class));
    order.verifyNoMoreInteractions();
  }

  @Test
  @DisplayName("ImprovementActionUpdatedは、改善アクションID・レトロスペクティブID・更新後の進捗・状態・更新者（操作者）・更新日時（Clockの時刻）を持つ（EVT-AD-013、P5）")
  void shouldPublishUpdatedValues() {
    givenUpdatable();

    service.execute(command());

    ImprovementActionUpdated event = publishedEvent();
    assertThat(event.improvementActionId()).isEqualTo(IMPROVEMENT_ACTION_ID);
    assertThat(event.retrospectiveId()).isEqualTo(RETROSPECTIVE_ID);
    assertThat(event.progress()).isEqualTo(PROGRESS);
    assertThat(event.status()).isEqualTo(ImprovementActionStatus.IN_PROGRESS);
    assertThat(event.updatedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.updatedAt()).isEqualTo(FIXED_TIME);
  }

  // ---- 前置条件・権限 ----

  @Test
  @DisplayName("レトロスペクティブが存在しないとき、EntityNotFoundExceptionとなり、スプリントの照会・権限の判定・改善アクションの取得・保存・イベント発行をしない")
  void shouldRejectWhenRetrospectiveNotFound() {
    when(retrospectiveRepository.findById(RETROSPECTIVE_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(retrospectiveTargetSprintQuery, releasePlanningRoleCheck);
    assertActionNotLookedUp();
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("レトロスペクティブのスプリントが存在しない（論理削除済みを含む）とき、EntityNotFoundExceptionとなり、権限の判定・改善アクションの取得・保存・イベント発行をしない")
  void shouldRejectWhenSprintNotFound() {
    givenRetrospectiveExists();
    when(retrospectiveTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(releasePlanningRoleCheck);
    assertActionNotLookedUp();
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者がSMでも開発者でもないとき、権限エラーとなり、改善アクションの取得・保存・イベント発行をしない（判定順: 403 → 改善アクションの404）")
  void shouldRejectWhenActorIsNotScrumMasterOrDeveloper() {
    givenRetrospectiveExists();
    givenSprintExists();
    givenActorAllowed(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(ReleasePlanPermissionDeniedException.class);
    assertActionNotLookedUp();
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("レトロスペクティブに指定した改善アクションがないとき、EntityNotFoundExceptionとなり保存もイベント発行もしない（前置条件）")
  void shouldRejectWhenActionNotFound() {
    givenPermitted();
    givenAction(null);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class)
        .satisfies(e -> assertThat(e.getMessage()).containsIgnoringCase("improvement action"));
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("改善アクションが別のレトロスペクティブに属するとき、EntityNotFoundExceptionとなり、その改善アクションを書き換えず保存もイベント発行もしない")
  void shouldRejectActionOfAnotherRetrospective() {
    givenPermitted();
    ImprovementAction ofAnotherRetrospective = actionOf(OTHER_RETROSPECTIVE_ID);
    // ID だけで取得した場合は別のレトロスペクティブの改善アクションが見つかる状態にし、所属を確かめない誤りを検出する
    lenient()
        .when(improvementActionRepository.findById(IMPROVEMENT_ACTION_ID))
        .thenReturn(Optional.of(ofAnotherRetrospective));
    lenient()
        .when(
            improvementActionRepository.findByIdAndRetrospectiveId(
                IMPROVEMENT_ACTION_ID, RETROSPECTIVE_ID))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
    assertActionUnchanged(ofAnotherRetrospective, ImprovementActionStatus.NOT_STARTED);
  }

  // ---- 状態遷移ルール（制約2）と終端状態 ----

  @Test
  @DisplayName("効果確認中（終端状態）の改善アクションを更新したとき、IllegalStateExceptionとなり、値を変えず保存もイベント発行もしない")
  void shouldRejectWhenActionIsTerminal() {
    givenPermitted();
    ImprovementAction terminal = actionIn(ImprovementActionStatus.EFFECT_VERIFYING);
    givenAction(terminal);

    assertThatThrownBy(
            () -> service.execute(command(PROGRESS, ImprovementActionStatus.EFFECT_VERIFYING)))
        .isInstanceOf(IllegalStateException.class)
        .isNotInstanceOf(ReleasePlanPermissionDeniedException.class);
    assertNothingSavedOrPublished();
    assertActionUnchanged(terminal, ImprovementActionStatus.EFFECT_VERIFYING);
  }

  @Test
  @DisplayName("状態遷移ルールに反する変更（未着手→完了の飛び越し）のとき、IllegalStateExceptionとなり、値を変えず保存もイベント発行もしない（制約2）")
  void shouldRejectInvalidTransition() {
    givenPermitted();
    ImprovementAction action = notStartedAction();
    givenAction(action);

    assertThatThrownBy(() -> service.execute(command(PROGRESS, ImprovementActionStatus.COMPLETED)))
        .isInstanceOf(IllegalStateException.class);
    assertNothingSavedOrPublished();
    assertActionUnchanged(action, ImprovementActionStatus.NOT_STARTED);
  }

  // ---- 同時の更新（楽観ロック） ----

  @Test
  @DisplayName("同時の更新で保存時に楽観ロックに失敗したとき、IllegalStateException（409）に変換し、リリース計画用のメッセージやDBのメッセージを含めず、イベントを発行しない")
  void shouldConvertOptimisticLockFailureToConflict() {
    givenPermitted();
    givenAction(notStartedAction());
    String ormMessage = "Row was updated or deleted by another transaction: secret_detail";
    when(improvementActionRepository.saveAndFlush(any(ImprovementAction.class)))
        .thenThrow(new OptimisticLockingFailureException(ormMessage));

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .satisfies(
            e ->
                assertThat(e.getMessage())
                    .containsIgnoringCase("improvement action")
                    .doesNotContainIgnoringCase("secret_detail")
                    // 既存ハンドラーのリリース計画用メッセージを流用しない
                    .doesNotContainIgnoringCase("release plan"));
    verifyNoInteractions(eventPublisher);
  }

  // ---- 入力の検証（ドメイン、代替フロー4a・制約1） ----

  @Test
  @DisplayName("進捗が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（代替フロー4a・制約1）")
  void shouldRejectBlankProgressWithoutSaving() {
    givenPermitted();
    ImprovementAction action = notStartedAction();
    givenAction(action);

    assertThatThrownBy(() -> service.execute(command(" ", ImprovementActionStatus.IN_PROGRESS)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
    assertActionUnchanged(action, ImprovementActionStatus.NOT_STARTED);
  }
}
