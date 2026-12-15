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
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.agiloom.releaseManagement.spi.ImprovementActionRecorded;
import undecided.agiloom.releaseManagement.spi.ImprovementActionStatus;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprint;
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprintQuery;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 改善アクション記録コマンドサービスの単体テスト（UC-AD-019）。
 *
 * <p>改善アクション（INF-AD-09）にはプロダクトもスプリントもないため、権限の判定に使うプロダクトはパスで指定したレトロスペクティブ →
 * そのスプリント（spi のポート {@link RetrospectiveTargetSprintQuery}）→ プロダクトの順で得る（docs/plans/issue-792-plan.md R3）。
 * 判定の順序はレトロスペクティブの存在（404）→ スプリントの存在（404）→ 権限（403）→ 同一性（409）→ ドメインの入力規則（400）と
 * する。同一性はレトロスペクティブごとのアクション名・担当者・期限の組で判定する（INF-AD-09 同一性、R7）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("改善アクション記録コマンドサービスの単体テスト（UC-AD-019）")
class RecordImprovementActionCommandServiceTest {

  // ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RETROSPECTIVE_ID = SnowflakeId.of(9601L);
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId RETROSPECTIVE_AUTHOR_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId IMPROVEMENT_ACTION_ID = SnowflakeId.of(9701L);

  private static final String NAME = "レビュー担当の輪番制";
  private static final String CONTENT = "毎朝のデイリースクラムでレビュー担当を1人決める";
  private static final String ASSIGNEE = "山田太郎";
  private static final LocalDate DUE_DATE = LocalDate.of(2027, 1, 15);

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 15, 10, 30);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private RetrospectiveRepository retrospectiveRepository;
  @Mock private RetrospectiveTargetSprintQuery retrospectiveTargetSprintQuery;
  @Mock private ImprovementActionRepository improvementActionRepository;
  @Mock private ReleasePlanningRoleCheck releasePlanningRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RecordImprovementActionCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new RecordImprovementActionCommandService(
            retrospectiveRepository,
            retrospectiveTargetSprintQuery,
            improvementActionRepository,
            releasePlanningRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private static RecordImprovementActionCommand command(String name, String content) {
    return new RecordImprovementActionCommand(
        RETROSPECTIVE_ID, name, content, ASSIGNEE, DUE_DATE, ACTOR_ID);
  }

  private static RecordImprovementActionCommand command() {
    return command(NAME, CONTENT);
  }

  /** 対象スプリント（SPRINT_ID）のレトロスペクティブ。作成者は操作者と別の従業員にする。 */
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

  private void givenSameActionExists(boolean exists) {
    when(improvementActionRepository.existsByRetrospectiveIdAndNameAndAssigneeAndDueDate(
            RETROSPECTIVE_ID, NAME, ASSIGNEE, DUE_DATE))
        .thenReturn(exists);
  }

  private void givenPermitted() {
    givenRetrospectiveExists();
    givenSprintExists();
    givenActorAllowed(true);
  }

  private void givenRecordable() {
    givenPermitted();
    givenSameActionExists(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(IMPROVEMENT_ACTION_ID);
    when(improvementActionRepository.saveAndFlush(any(ImprovementAction.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  private ImprovementAction savedAction() {
    ArgumentCaptor<ImprovementAction> captor = ArgumentCaptor.forClass(ImprovementAction.class);
    verify(improvementActionRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private ImprovementActionRecorded publishedEvent() {
    ArgumentCaptor<ImprovementActionRecorded> captor =
        ArgumentCaptor.forClass(ImprovementActionRecorded.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(improvementActionRepository, never()).saveAndFlush(any());
    verify(improvementActionRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("SM・開発者が記録したとき、Snowflake IDで採番し、入力内容・レトロスペクティブID・操作者を作成者・Clockの時刻で未着手として保存してIDを返す（基本フロー5）")
  void shouldSaveNotStartedImprovementAction() {
    givenRecordable();

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(IMPROVEMENT_ACTION_ID);
    ImprovementAction saved = savedAction();
    assertThat(saved.getId()).isEqualTo(IMPROVEMENT_ACTION_ID);
    assertThat(saved.getRetrospectiveId()).isEqualTo(RETROSPECTIVE_ID);
    assertThat(saved.getName()).isEqualTo(NAME);
    assertThat(saved.getContent()).isEqualTo(CONTENT);
    assertThat(saved.getAssignee()).isEqualTo(ASSIGNEE);
    assertThat(saved.getDueDate()).isEqualTo(DUE_DATE);
    assertThat(saved.getStatus()).isEqualTo(ImprovementActionStatus.NOT_STARTED);
    assertThat(saved.getCreatedBy()).isEqualTo(ACTOR_ID);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("権限は、レトロスペクティブのスプリントから得たプロダクトIDと操作者で、SMまたは開発者かを判定する（ACT-03・ACT-04、BUC-AD-08 制約2、R3）")
  void shouldCheckScrumMasterOrDeveloperWithProductOfRetrospectiveSprint() {
    givenRecordable();

    service.execute(command());

    verify(retrospectiveTargetSprintQuery).findById(SPRINT_ID);
    verify(releasePlanningRoleCheck).isScrumMasterOrDeveloper(PRODUCT_ID, ACTOR_ID);
    verify(releasePlanningRoleCheck, never()).isProductOwnerOrDeveloper(any(), any());
    verify(releasePlanningRoleCheck, never()).isDeveloper(any(), any());
    verify(releasePlanningRoleCheck, never()).isProductOwner(any(), any());
  }

  @Test
  @DisplayName("記録したとき、保存の後にImprovementActionRecorded（EVT-AD-012）を1回だけ発行する（後置条件）")
  void shouldPublishImprovementActionRecordedAfterSave() {
    givenRecordable();

    service.execute(command());

    InOrder order = inOrder(improvementActionRepository, eventPublisher);
    order.verify(improvementActionRepository).saveAndFlush(any(ImprovementAction.class));
    order.verify(eventPublisher).publishEvent(any(ImprovementActionRecorded.class));
    order.verifyNoMoreInteractions();
  }

  @Test
  @DisplayName("ImprovementActionRecordedは、改善アクションID・レトロスペクティブID・アクション名・内容・担当者・期限・作成者（操作者）・作成日時（Clockの時刻）を持つ（EVT-AD-012 属性）")
  void shouldPublishRecordedValues() {
    givenRecordable();

    service.execute(command());

    ImprovementActionRecorded event = publishedEvent();
    assertThat(event.improvementActionId()).isEqualTo(IMPROVEMENT_ACTION_ID);
    assertThat(event.retrospectiveId()).isEqualTo(RETROSPECTIVE_ID);
    assertThat(event.name()).isEqualTo(NAME);
    assertThat(event.content()).isEqualTo(CONTENT);
    assertThat(event.assignee()).isEqualTo(ASSIGNEE);
    assertThat(event.dueDate()).isEqualTo(DUE_DATE);
    assertThat(event.createdBy()).isEqualTo(ACTOR_ID);
    assertThat(event.createdAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("レトロスペクティブが存在しないとき、EntityNotFoundExceptionとなり、スプリントの照会・権限・同一性の判定、保存、イベント発行をしない（判定順: 404 が最初）")
  void shouldRejectWhenRetrospectiveNotFound() {
    when(retrospectiveRepository.findById(RETROSPECTIVE_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(retrospectiveTargetSprintQuery);
    verifyNoInteractions(releasePlanningRoleCheck);
    verify(improvementActionRepository, never())
        .existsByRetrospectiveIdAndNameAndAssigneeAndDueDate(any(), any(), any(), any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("レトロスペクティブのスプリントが存在しない（論理削除済みを含む）とき、EntityNotFoundExceptionとなり、権限・同一性の判定、保存、イベント発行をしない")
  void shouldRejectWhenSprintNotFound() {
    givenRetrospectiveExists();
    when(retrospectiveTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(releasePlanningRoleCheck);
    verify(improvementActionRepository, never())
        .existsByRetrospectiveIdAndNameAndAssigneeAndDueDate(any(), any(), any(), any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者がプロダクトのSM・開発者でないとき、権限エラーとなり、同一性の判定・保存・イベント発行をしない（判定順: 403 → 409、重複の有無を明かさない）")
  void shouldRejectWhenActorIsNotScrumMasterOrDeveloper() {
    givenRetrospectiveExists();
    givenSprintExists();
    givenActorAllowed(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(ReleasePlanPermissionDeniedException.class);
    verify(improvementActionRepository, never())
        .existsByRetrospectiveIdAndNameAndAssigneeAndDueDate(any(), any(), any(), any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("同じレトロスペクティブにアクション名・担当者・期限が同じ改善アクションがあるとき、IllegalStateExceptionとなり保存もイベント発行もしない（INF-AD-09 同一性、R7）")
  void shouldRejectWhenSameActionAlreadyExists() {
    givenPermitted();
    givenSameActionExists(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .isNotInstanceOf(ReleasePlanPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("同時の記録で保存時に一意制約に違反したとき、IllegalStateException（409）に変換し、DBのメッセージを含めず、イベントを発行しない")
  void shouldConvertUniqueViolationToConflict() {
    givenPermitted();
    givenSameActionExists(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(IMPROVEMENT_ACTION_ID);
    String dbMessage =
        "duplicate key value violates unique constraint uk_improvement_actions_secret_detail";
    when(improvementActionRepository.saveAndFlush(any(ImprovementAction.class)))
        .thenThrow(new DataIntegrityViolationException(dbMessage));

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .satisfies(
            e ->
                assertThat(e.getMessage())
                    .doesNotContainIgnoringCase("duplicate key")
                    .doesNotContainIgnoringCase("uk_improvement_actions_secret_detail")
                    // 既存ハンドラーの計画用メッセージ（リリース名・対象バージョンの重複）を流用しない
                    .doesNotContainIgnoringCase("same name and target version"));
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("内容が空白だけのとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（代替フロー3a・制約1）")
  void shouldRejectBlankContentWithoutSaving() {
    // 空白の検査を権限・同一性の確認の前後どちらで行っても、拒否されることだけを確かめる
    lenient()
        .when(retrospectiveRepository.findById(RETROSPECTIVE_ID))
        .thenReturn(Optional.of(retrospective()));
    lenient()
        .when(retrospectiveTargetSprintQuery.findById(SPRINT_ID))
        .thenReturn(Optional.of(new RetrospectiveTargetSprint(SPRINT_ID, PRODUCT_ID)));
    lenient()
        .when(releasePlanningRoleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(true);
    lenient()
        .when(
            improvementActionRepository.existsByRetrospectiveIdAndNameAndAssigneeAndDueDate(
                any(), any(), any(), any()))
        .thenReturn(false);
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(IMPROVEMENT_ACTION_ID);

    assertThatThrownBy(() -> service.execute(command(NAME, "   ")))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }
}
