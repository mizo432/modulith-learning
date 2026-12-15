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
import org.springframework.dao.DataIntegrityViolationException;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.agiloom.releaseManagement.spi.RetrospectiveRecorded;
import undecided.agiloom.releaseManagement.spi.RetrospectiveStatus;
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprint;
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprintQuery;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * レトロスペクティブ記録コマンドサービスの単体テスト（UC-AD-017）。
 *
 * <p>対象スプリントは releaseManagement の spi に置くポート（{@link RetrospectiveTargetSprintQuery}）で照会し、権限はそのスプリントの
 * プロダクト ID で判定する（docs/plans/issue-790-plan.md）。判定の順序は スプリントの存在（404）→ 権限（403）→ 単一性（409）
 * → ドメインの入力規則（400）とする。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("レトロスペクティブ記録コマンドサービスの単体テスト（UC-AD-017）")
class RecordRetrospectiveCommandServiceTest {

  // スプリント ID・プロダクト ID・操作者・レトロスペクティブ ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId SPRINT_ID = SnowflakeId.of(5001L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8002L);
  private static final SnowflakeId RETROSPECTIVE_ID = SnowflakeId.of(9601L);

  private static final LocalDateTime HELD_AT = LocalDateTime.of(2026, 12, 14, 15, 0);
  private static final String KEEP = "デイリースクラムを15分以内に終えられた";
  private static final String PROBLEM = "レビュー待ちのプルリクエストが滞留した";
  private static final String TRY = "レビュー担当を毎朝決める";
  private static final Integer PARTICIPANT_COUNT = 6;

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 15, 10, 30);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private RetrospectiveTargetSprintQuery retrospectiveTargetSprintQuery;
  @Mock private RetrospectiveRepository retrospectiveRepository;
  @Mock private ReleasePlanningRoleCheck releasePlanningRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RecordRetrospectiveCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new RecordRetrospectiveCommandService(
            retrospectiveTargetSprintQuery,
            retrospectiveRepository,
            releasePlanningRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private static RecordRetrospectiveCommand command(
      @Nullable String keep, @Nullable String problem, @Nullable String tryItem) {
    return new RecordRetrospectiveCommand(
        SPRINT_ID, HELD_AT, keep, problem, tryItem, PARTICIPANT_COUNT, ACTOR_ID);
  }

  private static RecordRetrospectiveCommand command() {
    return command(KEEP, PROBLEM, TRY);
  }

  private void givenSprintExists() {
    when(retrospectiveTargetSprintQuery.findById(SPRINT_ID))
        .thenReturn(Optional.of(new RetrospectiveTargetSprint(SPRINT_ID, PRODUCT_ID)));
  }

  private void givenActorAllowed(boolean allowed) {
    when(releasePlanningRoleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(allowed);
  }

  private void givenRetrospectiveExists(boolean exists) {
    when(retrospectiveRepository.existsBySprintId(SPRINT_ID)).thenReturn(exists);
  }

  private void givenRecordable() {
    givenSprintExists();
    givenActorAllowed(true);
    givenRetrospectiveExists(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(RETROSPECTIVE_ID);
    when(retrospectiveRepository.saveAndFlush(any(Retrospective.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  private Retrospective savedRetrospective() {
    ArgumentCaptor<Retrospective> captor = ArgumentCaptor.forClass(Retrospective.class);
    verify(retrospectiveRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private RetrospectiveRecorded publishedEvent() {
    ArgumentCaptor<RetrospectiveRecorded> captor =
        ArgumentCaptor.forClass(RetrospectiveRecorded.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(retrospectiveRepository, never()).saveAndFlush(any());
    verify(retrospectiveRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("SM・開発者が記録したとき、Snowflake IDで採番し、入力内容・スプリントID・操作者を作成者・Clockの時刻で記録済として保存してIDを返す（基本フロー5）")
  void shouldSaveRecordedRetrospective() {
    givenRecordable();

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(RETROSPECTIVE_ID);
    Retrospective saved = savedRetrospective();
    assertThat(saved.getId()).isEqualTo(RETROSPECTIVE_ID);
    assertThat(saved.getSprintId()).isEqualTo(SPRINT_ID);
    assertThat(saved.getHeldAt()).isEqualTo(HELD_AT);
    assertThat(saved.getKeep()).isEqualTo(KEEP);
    assertThat(saved.getProblem()).isEqualTo(PROBLEM);
    assertThat(saved.getTryItem()).isEqualTo(TRY);
    assertThat(saved.getParticipantCount()).isEqualTo(PARTICIPANT_COUNT);
    assertThat(saved.getStatus()).isEqualTo(RetrospectiveStatus.RECORDED);
    assertThat(saved.getCreatedBy()).isEqualTo(ACTOR_ID);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("権限は照会したスプリントのプロダクトIDと操作者で、SMまたは開発者かを判定する（ACT-03・ACT-04、BUC-AD-08）")
  void shouldCheckScrumMasterOrDeveloperWithSprintProduct() {
    givenRecordable();

    service.execute(command());

    verify(releasePlanningRoleCheck).isScrumMasterOrDeveloper(PRODUCT_ID, ACTOR_ID);
    verify(releasePlanningRoleCheck, never()).isProductOwnerOrDeveloper(any(), any());
    verify(releasePlanningRoleCheck, never()).isDeveloper(any(), any());
    verify(releasePlanningRoleCheck, never()).isProductOwner(any(), any());
  }

  @Test
  @DisplayName("記録したとき、保存の後にRetrospectiveRecorded（EVT-AD-011）を1回だけ発行する（後置条件）")
  void shouldPublishRetrospectiveRecordedAfterSave() {
    givenRecordable();

    service.execute(command());

    InOrder order = inOrder(retrospectiveRepository, eventPublisher);
    order.verify(retrospectiveRepository).saveAndFlush(any(Retrospective.class));
    order.verify(eventPublisher).publishEvent(any(RetrospectiveRecorded.class));
    order.verifyNoMoreInteractions();
  }

  @Test
  @DisplayName("RetrospectiveRecordedは、レトロスペクティブID・スプリントID・開催日時・Keep・Problem・Try・作成者（操作者）・作成日時（Clockの時刻）を持つ（EVT-AD-011 属性）")
  void shouldPublishRecordedValues() {
    givenRecordable();

    service.execute(command());

    RetrospectiveRecorded event = publishedEvent();
    assertThat(event.retrospectiveId()).isEqualTo(RETROSPECTIVE_ID);
    assertThat(event.sprintId()).isEqualTo(SPRINT_ID);
    assertThat(event.heldAt()).isEqualTo(HELD_AT);
    assertThat(event.keep()).isEqualTo(KEEP);
    assertThat(event.problem()).isEqualTo(PROBLEM);
    assertThat(event.tryItem()).isEqualTo(TRY);
    assertThat(event.createdBy()).isEqualTo(ACTOR_ID);
    assertThat(event.createdAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("空白だけのKeep・Problemで記録したとき、保存とイベントのどちらでもnullになる")
  void shouldNormalizeBlankItems() {
    givenRecordable();

    service.execute(command("  ", " ", TRY));

    Retrospective saved = savedRetrospective();
    assertThat(saved.getKeep()).isNull();
    assertThat(saved.getProblem()).isNull();
    assertThat(saved.getTryItem()).isEqualTo(TRY);
    RetrospectiveRecorded event = publishedEvent();
    assertThat(event.keep()).isNull();
    assertThat(event.problem()).isNull();
    assertThat(event.tryItem()).isEqualTo(TRY);
  }

  @Test
  @DisplayName("スプリントが存在しない（論理削除済みを含む）とき、EntityNotFoundExceptionとなり、権限・重複の判定、保存、イベント発行をしない（前置条件）")
  void shouldRejectWhenSprintNotFound() {
    when(retrospectiveTargetSprintQuery.findById(SPRINT_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(releasePlanningRoleCheck);
    verify(retrospectiveRepository, never()).existsBySprintId(any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者がスプリントのプロダクトのSM・開発者でないとき、権限エラーとなり、重複の判定・保存・イベント発行をしない（判定順: 403 → 409）")
  void shouldRejectWhenActorIsNotScrumMasterOrDeveloper() {
    givenSprintExists();
    givenActorAllowed(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(ReleasePlanPermissionDeniedException.class);
    verify(retrospectiveRepository, never()).existsBySprintId(any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("スプリントにレトロスペクティブがすでにあるとき、IllegalStateExceptionとなり保存もイベント発行もしない（INF-AD-08 単一性）")
  void shouldRejectWhenRetrospectiveAlreadyExists() {
    givenSprintExists();
    givenActorAllowed(true);
    givenRetrospectiveExists(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .isNotInstanceOf(ReleasePlanPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("同時の記録で保存時に一意制約に違反したとき、IllegalStateException（409）に変換し、DBのメッセージを含めず、イベントを発行しない")
  void shouldConvertUniqueViolationToConflict() {
    givenSprintExists();
    givenActorAllowed(true);
    givenRetrospectiveExists(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(RETROSPECTIVE_ID);
    String dbMessage =
        "duplicate key value violates unique constraint uk_retrospectives_secret_detail";
    when(retrospectiveRepository.saveAndFlush(any(Retrospective.class)))
        .thenThrow(new DataIntegrityViolationException(dbMessage));

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .satisfies(
            e ->
                assertThat(e.getMessage())
                    .doesNotContainIgnoringCase("duplicate key")
                    .doesNotContainIgnoringCase("uk_retrospectives_secret_detail")
                    // 既存ハンドラーの計画用メッセージ（リリース名・対象バージョンの重複）を流用しない
                    .doesNotContainIgnoringCase("same name and target version"));
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("Keep・Problem・Tryがすべて空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（代替フロー3a・制約1）")
  void shouldRejectAllBlankReflectionWithoutSaving() {
    // 空白の検査を権限・重複の確認の前後どちらで行っても、拒否されることだけを確かめる
    lenient()
        .when(retrospectiveTargetSprintQuery.findById(SPRINT_ID))
        .thenReturn(Optional.of(new RetrospectiveTargetSprint(SPRINT_ID, PRODUCT_ID)));
    lenient()
        .when(releasePlanningRoleCheck.isScrumMasterOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(true);
    lenient().when(retrospectiveRepository.existsBySprintId(SPRINT_ID)).thenReturn(false);
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(RETROSPECTIVE_ID);

    assertThatThrownBy(() -> service.execute(command(" ", "", null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }
}
