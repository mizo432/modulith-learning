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
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.agiloom.releaseManagement.spi.ReleaseNoteStatus;
import undecided.agiloom.releaseManagement.spi.ReleaseNoteUpdated;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースノート更新コマンドサービスの単体テスト（UC-AD-005）。
 *
 * <p>判定の順序は 計画の存在（404）→ 権限（403）→ ノートの存在（404）→ 終端状態（409）とする（docs/plans/issue-778-plan.md）。
 * 拒否した場合は保存もイベント発行もしないことを確かめる。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("リリースノート更新コマンドサービスの単体テスト（UC-AD-005）")
class UpdateReleaseNoteCommandServiceTest {

  // 計画 ID・プロダクト ID・計画の作成者・ノートの作成者・操作者・ノート ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId PLAN_CREATED_BY = SnowflakeId.of(7001L);
  private static final SnowflakeId NOTE_CREATED_BY = SnowflakeId.of(7501L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId RELEASE_NOTE_ID = SnowflakeId.of(9101L);

  private static final String RELEASE_NAME = "2027年1月リリース";
  private static final String TARGET_VERSION = "1.2.0";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);
  private static final LocalDateTime PLAN_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String OLD_CHANGES = "ログイン画面の表示速度を改善した";
  private static final String OLD_KNOWN_ISSUES = "Safari 16 で一覧の並び順が崩れることがある";
  private static final String OLD_UPGRADE_INSTRUCTIONS = "キャッシュを削除してから再ログインする";
  private static final LocalDateTime NOTE_CREATED_AT = LocalDateTime.of(2026, 12, 10, 9, 0);

  private static final String NEW_CHANGES = "検索結果の件数表示を修正した";
  private static final String NEW_KNOWN_ISSUES = "大量データの CSV 出力に時間がかかる";
  private static final String NEW_UPGRADE_INSTRUCTIONS = "設定ファイルの search.limit を見直す";

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 14, 10, 30);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private ReleasePlanRepository releasePlanRepository;
  @Mock private ReleaseNoteRepository releaseNoteRepository;
  @Mock private ReleasePlanningRoleCheck releasePlanningRoleCheck;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateReleaseNoteCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new UpdateReleaseNoteCommandService(
            releasePlanRepository,
            releaseNoteRepository,
            releasePlanningRoleCheck,
            eventPublisher,
            FIXED_CLOCK);
  }

  private static ReleasePlan existingPlan() {
    return ReleasePlan.plan(
        RELEASE_PLAN_ID,
        PRODUCT_ID,
        RELEASE_NAME,
        TARGET_VERSION,
        PLANNED_DATE,
        null,
        PLAN_CREATED_BY,
        PLAN_CREATED_AT);
  }

  private static ReleaseNote draftNote() {
    return ReleaseNote.create(
        RELEASE_NOTE_ID,
        RELEASE_PLAN_ID,
        OLD_CHANGES,
        OLD_KNOWN_ISSUES,
        OLD_UPGRADE_INSTRUCTIONS,
        NOTE_CREATED_BY,
        NOTE_CREATED_AT);
  }

  /** 公開済みのノート。公開の操作は UC-AD-005 の範囲外のため、フィールドを直接設定する。 */
  private static ReleaseNote publishedNote() {
    ReleaseNote note = draftNote();
    ReflectionTestUtils.setField(note, "status", ReleaseNoteStatus.PUBLISHED);
    ReflectionTestUtils.setField(note, "publishedAt", NOTE_CREATED_AT.plusHours(1));
    return note;
  }

  private static UpdateReleaseNoteCommand command(
      String changes, @Nullable String knownIssues, @Nullable String upgradeInstructions) {
    return new UpdateReleaseNoteCommand(
        RELEASE_PLAN_ID, changes, knownIssues, upgradeInstructions, ACTOR_ID);
  }

  private static UpdateReleaseNoteCommand command() {
    return command(NEW_CHANGES, NEW_KNOWN_ISSUES, NEW_UPGRADE_INSTRUCTIONS);
  }

  private void givenPlanExists() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.of(existingPlan()));
  }

  private void givenActorAllowed(boolean allowed) {
    when(releasePlanningRoleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(allowed);
  }

  private void givenNote(@Nullable ReleaseNote note) {
    when(releaseNoteRepository.findByReleasePlanId(RELEASE_PLAN_ID))
        .thenReturn(Optional.ofNullable(note));
  }

  private void givenUpdatable() {
    givenPlanExists();
    givenActorAllowed(true);
    givenNote(draftNote());
    when(releaseNoteRepository.saveAndFlush(any(ReleaseNote.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  private ReleaseNote savedNote() {
    ArgumentCaptor<ReleaseNote> captor = ArgumentCaptor.forClass(ReleaseNote.class);
    verify(releaseNoteRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private ReleaseNoteUpdated publishedEvent() {
    ArgumentCaptor<ReleaseNoteUpdated> captor = ArgumentCaptor.forClass(ReleaseNoteUpdated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(releaseNoteRepository, never()).saveAndFlush(any());
    verify(releaseNoteRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("PO・開発者が更新したとき、計画のノートの3項目をClockの時刻で更新して保存し、ノートIDを返す（基本フロー4〜6）")
  void shouldSaveUpdatedReleaseNote() {
    givenUpdatable();

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(RELEASE_NOTE_ID);
    ReleaseNote saved = savedNote();
    assertThat(saved.getId()).isEqualTo(RELEASE_NOTE_ID);
    assertThat(saved.getReleasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(saved.getChanges()).isEqualTo(NEW_CHANGES);
    assertThat(saved.getKnownIssues()).isEqualTo(NEW_KNOWN_ISSUES);
    assertThat(saved.getUpgradeInstructions()).isEqualTo(NEW_UPGRADE_INSTRUCTIONS);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("更新しても、作成者（操作者で上書きしない）・作成日時・状態（ドラフト）・公開日時は変わらない")
  void shouldKeepCreatorAndStatus() {
    givenUpdatable();

    service.execute(command());

    ReleaseNote saved = savedNote();
    assertThat(saved.getCreatedBy()).isEqualTo(NOTE_CREATED_BY);
    assertThat(saved.getCreatedAt()).isEqualTo(NOTE_CREATED_AT);
    assertThat(saved.getStatus()).isEqualTo(ReleaseNoteStatus.DRAFT);
    assertThat(saved.getPublishedAt()).isNull();
  }

  @Test
  @DisplayName("権限は保存済みの計画のプロダクトIDと操作者で判定する（ACT-02・ACT-04、BUC-AD-02 制約2）")
  void shouldCheckPermissionWithStoredProductId() {
    givenUpdatable();

    service.execute(command());

    verify(releasePlanningRoleCheck).isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID);
  }

  @Test
  @DisplayName("更新したとき、保存の後にReleaseNoteUpdated（EVT-AD-004）を1回だけ発行する（後置条件）")
  void shouldPublishReleaseNoteUpdatedAfterSave() {
    givenUpdatable();

    service.execute(command());

    InOrder order = inOrder(releaseNoteRepository, eventPublisher);
    order.verify(releaseNoteRepository).saveAndFlush(any(ReleaseNote.class));
    order.verify(eventPublisher).publishEvent(any(ReleaseNoteUpdated.class));
    order.verifyNoMoreInteractions();
  }

  @Test
  @DisplayName("ReleaseNoteUpdatedは、ノートID・計画ID・計画のプロダクトID・リリース名・対象バージョン・更新後の3項目・更新者（操作者）・更新日時（Clockの時刻）を持つ（EVT-AD-004）")
  void shouldPublishUpdatedValues() {
    givenUpdatable();

    service.execute(command());

    ReleaseNoteUpdated event = publishedEvent();
    assertThat(event.releaseNoteId()).isEqualTo(RELEASE_NOTE_ID);
    assertThat(event.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(event.productId()).isEqualTo(PRODUCT_ID);
    assertThat(event.releaseName()).isEqualTo(RELEASE_NAME);
    assertThat(event.targetVersion()).isEqualTo(TARGET_VERSION);
    assertThat(event.changes()).isEqualTo(NEW_CHANGES);
    assertThat(event.knownIssues()).isEqualTo(NEW_KNOWN_ISSUES);
    assertThat(event.upgradeInstructions()).isEqualTo(NEW_UPGRADE_INSTRUCTIONS);
    assertThat(event.updatedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.updatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("空白だけ・省略の既知の問題・アップグレード手順で更新したとき、保存とイベントのどちらでもnullになり、既存の値は残らない")
  void shouldClearOptionalFields() {
    givenUpdatable();

    service.execute(command(NEW_CHANGES, "  ", null));

    ReleaseNote saved = savedNote();
    assertThat(saved.getKnownIssues()).isNull();
    assertThat(saved.getUpgradeInstructions()).isNull();
    ReleaseNoteUpdated event = publishedEvent();
    assertThat(event.knownIssues()).isNull();
    assertThat(event.upgradeInstructions()).isNull();
  }

  @Test
  @DisplayName("計画が存在しないとき、EntityNotFoundExceptionとなり、権限の判定・ノートの取得・保存・イベント発行をしない（前置条件）")
  void shouldRejectWhenReleasePlanNotFound() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(releasePlanningRoleCheck);
    verify(releaseNoteRepository, never()).findByReleasePlanId(any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者が計画のプロダクトのPO・開発者でないとき、権限エラーとなり、ノートの取得・保存・イベント発行をしない（判定順: 403 → ノートの404）")
  void shouldRejectWhenActorIsNotProductOwnerOrDeveloper() {
    givenPlanExists();
    givenActorAllowed(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(ReleasePlanPermissionDeniedException.class);
    verify(releaseNoteRepository, never()).findByReleasePlanId(any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("計画にリリースノートがないとき、EntityNotFoundExceptionとなり保存もイベント発行もしない（前置条件: リリースノートが存在すること）")
  void shouldRejectWhenReleaseNoteNotFound() {
    givenPlanExists();
    givenActorAllowed(true);
    givenNote(null);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("公開済み（終端状態）のノートを更新したとき、IllegalStateExceptionとなり保存もイベント発行もしない（終端状態は完全不変）")
  void shouldRejectWhenReleaseNoteIsPublished() {
    givenPlanExists();
    givenActorAllowed(true);
    ReleaseNote published = publishedNote();
    givenNote(published);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .isNotInstanceOf(ReleasePlanPermissionDeniedException.class);
    assertNothingSavedOrPublished();
    assertThat(published.getChanges()).isEqualTo(OLD_CHANGES);
    assertThat(published.getStatus()).isEqualTo(ReleaseNoteStatus.PUBLISHED);
  }

  @Test
  @DisplayName("同時の更新で保存時に楽観ロックに失敗したとき、IllegalStateException（409）に変換し、計画用のメッセージやDBのメッセージを含めず、イベントを発行しない")
  void shouldConvertOptimisticLockFailureToConflict() {
    givenPlanExists();
    givenActorAllowed(true);
    givenNote(draftNote());
    String ormMessage = "Row was updated or deleted by another transaction: secret_detail";
    when(releaseNoteRepository.saveAndFlush(any(ReleaseNote.class)))
        .thenThrow(new OptimisticLockingFailureException(ormMessage));

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .satisfies(
            e ->
                assertThat(e.getMessage())
                    .containsIgnoringCase("release note")
                    .doesNotContainIgnoringCase("secret_detail")
                    // 既存ハンドラーの計画用メッセージを流用しない
                    .doesNotContainIgnoringCase("release plan"));
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("変更内容が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（代替フロー4a・制約1）")
  void shouldRejectBlankChangesWithoutSaving() {
    // 空白の検査を権限・ノートの確認の前後どちらで行っても、拒否されることだけを確かめる
    lenient()
        .when(releasePlanRepository.findById(RELEASE_PLAN_ID))
        .thenReturn(Optional.of(existingPlan()));
    lenient()
        .when(releasePlanningRoleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(true);
    lenient()
        .when(releaseNoteRepository.findByReleasePlanId(RELEASE_PLAN_ID))
        .thenReturn(Optional.of(draftNote()));

    assertThatThrownBy(
            () -> service.execute(command(" ", NEW_KNOWN_ISSUES, NEW_UPGRADE_INSTRUCTIONS)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }
}
