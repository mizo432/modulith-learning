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
import org.springframework.dao.DataIntegrityViolationException;
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.agiloom.releaseManagement.spi.ReleaseNoteCreated;
import undecided.agiloom.releaseManagement.spi.ReleaseNoteStatus;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("リリースノート作成コマンドサービスの単体テスト（UC-AD-004）")
class CreateReleaseNoteCommandServiceTest {

  // 計画 ID・プロダクト ID・計画の作成者・操作者・ノート ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId PLAN_CREATED_BY = SnowflakeId.of(7001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId RELEASE_NOTE_ID = SnowflakeId.of(9101L);

  private static final String RELEASE_NAME = "2027年1月リリース";
  private static final String TARGET_VERSION = "1.2.0";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);
  private static final LocalDateTime PLAN_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String CHANGES = "ログイン画面の表示速度を改善した";
  private static final String KNOWN_ISSUES = "Safari 16 で一覧の並び順が崩れることがある";
  private static final String UPGRADE_INSTRUCTIONS = "キャッシュを削除してから再ログインする";

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 14, 10, 30);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private ReleasePlanRepository releasePlanRepository;
  @Mock private ReleaseNoteRepository releaseNoteRepository;
  @Mock private ReleasePlanningRoleCheck releasePlanningRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private CreateReleaseNoteCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new CreateReleaseNoteCommandService(
            releasePlanRepository,
            releaseNoteRepository,
            releasePlanningRoleCheck,
            snowflakeIdGenerator,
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

  private static CreateReleaseNoteCommand command(
      String changes, @Nullable String knownIssues, @Nullable String upgradeInstructions) {
    return new CreateReleaseNoteCommand(
        RELEASE_PLAN_ID, changes, knownIssues, upgradeInstructions, ACTOR_ID);
  }

  private static CreateReleaseNoteCommand command() {
    return command(CHANGES, KNOWN_ISSUES, UPGRADE_INSTRUCTIONS);
  }

  private void givenExisting() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.of(existingPlan()));
  }

  private void givenActorAllowed(boolean allowed) {
    when(releasePlanningRoleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(allowed);
  }

  private void givenNoteExists(boolean exists) {
    when(releaseNoteRepository.existsByReleasePlanId(RELEASE_PLAN_ID)).thenReturn(exists);
  }

  private void givenCreatable() {
    givenExisting();
    givenActorAllowed(true);
    givenNoteExists(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(RELEASE_NOTE_ID);
    when(releaseNoteRepository.saveAndFlush(any(ReleaseNote.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  private ReleaseNote savedNote() {
    ArgumentCaptor<ReleaseNote> captor = ArgumentCaptor.forClass(ReleaseNote.class);
    verify(releaseNoteRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private ReleaseNoteCreated publishedEvent() {
    ArgumentCaptor<ReleaseNoteCreated> captor = ArgumentCaptor.forClass(ReleaseNoteCreated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(releaseNoteRepository, never()).saveAndFlush(any());
    verify(releaseNoteRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("PO・開発者が作成したとき、Snowflake IDで採番し、入力内容・計画ID・操作者を作成者・Clockの時刻でドラフトとして保存してIDを返す（基本フロー5）")
  void shouldSaveDraftReleaseNote() {
    givenCreatable();

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(RELEASE_NOTE_ID);
    ReleaseNote saved = savedNote();
    assertThat(saved.getId()).isEqualTo(RELEASE_NOTE_ID);
    assertThat(saved.getReleasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(saved.getChanges()).isEqualTo(CHANGES);
    assertThat(saved.getKnownIssues()).isEqualTo(KNOWN_ISSUES);
    assertThat(saved.getUpgradeInstructions()).isEqualTo(UPGRADE_INSTRUCTIONS);
    assertThat(saved.getStatus()).isEqualTo(ReleaseNoteStatus.DRAFT);
    assertThat(saved.getPublishedAt()).isNull();
    assertThat(saved.getCreatedBy()).isEqualTo(ACTOR_ID);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("権限は保存済みの計画のプロダクトIDと操作者で判定する（ACT-02・ACT-04、BUC-AD-02 制約2）")
  void shouldCheckPermissionWithStoredProductId() {
    givenCreatable();

    service.execute(command());

    verify(releasePlanningRoleCheck).isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID);
  }

  @Test
  @DisplayName("作成したとき、保存の後にReleaseNoteCreated（EVT-AD-003）を1回だけ発行する（後置条件）")
  void shouldPublishReleaseNoteCreatedAfterSave() {
    givenCreatable();

    service.execute(command());

    InOrder order = inOrder(releaseNoteRepository, eventPublisher);
    order.verify(releaseNoteRepository).saveAndFlush(any(ReleaseNote.class));
    order.verify(eventPublisher).publishEvent(any(ReleaseNoteCreated.class));
    order.verifyNoMoreInteractions();
  }

  @Test
  @DisplayName("ReleaseNoteCreatedは、ノートID・計画ID・計画のプロダクトID・リリース名・対象バージョン・入力内容・作成者（操作者）・作成日時（Clockの時刻）を持つ（EVT-AD-003 属性）")
  void shouldPublishCreatedValues() {
    givenCreatable();

    service.execute(command());

    ReleaseNoteCreated event = publishedEvent();
    assertThat(event.releaseNoteId()).isEqualTo(RELEASE_NOTE_ID);
    assertThat(event.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(event.productId()).isEqualTo(PRODUCT_ID);
    assertThat(event.releaseName()).isEqualTo(RELEASE_NAME);
    assertThat(event.targetVersion()).isEqualTo(TARGET_VERSION);
    assertThat(event.changes()).isEqualTo(CHANGES);
    assertThat(event.knownIssues()).isEqualTo(KNOWN_ISSUES);
    assertThat(event.upgradeInstructions()).isEqualTo(UPGRADE_INSTRUCTIONS);
    assertThat(event.createdBy()).isEqualTo(ACTOR_ID);
    assertThat(event.createdAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("空白だけの既知の問題・アップグレード手順で作成したとき、保存とイベントのどちらでもnullになる")
  void shouldNormalizeBlankOptionalFields() {
    givenCreatable();

    service.execute(command(CHANGES, "  ", " "));

    ReleaseNote saved = savedNote();
    assertThat(saved.getKnownIssues()).isNull();
    assertThat(saved.getUpgradeInstructions()).isNull();
    ReleaseNoteCreated event = publishedEvent();
    assertThat(event.knownIssues()).isNull();
    assertThat(event.upgradeInstructions()).isNull();
  }

  @Test
  @DisplayName("計画が存在しないとき、EntityNotFoundExceptionとなり、権限・重複の判定、保存、イベント発行をしない（前置条件）")
  void shouldRejectWhenReleasePlanNotFound() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(releasePlanningRoleCheck);
    verify(releaseNoteRepository, never()).existsByReleasePlanId(any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者が計画のプロダクトのPO・開発者でないとき、権限エラーとなり、重複の判定・保存・イベント発行をしない（判定順: 403 → 409）")
  void shouldRejectWhenActorIsNotProductOwnerOrDeveloper() {
    givenExisting();
    givenActorAllowed(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(ReleasePlanPermissionDeniedException.class);
    verify(releaseNoteRepository, never()).existsByReleasePlanId(any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("計画にリリースノートがすでにあるとき、IllegalStateExceptionとなり保存もイベント発行もしない（INF-AD-02 単一性）")
  void shouldRejectWhenReleaseNoteAlreadyExists() {
    givenExisting();
    givenActorAllowed(true);
    givenNoteExists(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .isNotInstanceOf(ReleasePlanPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("同時の作成で保存時に一意制約に違反したとき、IllegalStateException（409）に変換し、DBのメッセージを含めず、イベントを発行しない")
  void shouldConvertUniqueViolationToConflict() {
    givenExisting();
    givenActorAllowed(true);
    givenNoteExists(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(RELEASE_NOTE_ID);
    String dbMessage =
        "duplicate key value violates unique constraint uk_release_notes_secret_detail";
    when(releaseNoteRepository.saveAndFlush(any(ReleaseNote.class)))
        .thenThrow(new DataIntegrityViolationException(dbMessage));

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .satisfies(
            e ->
                assertThat(e.getMessage())
                    .doesNotContainIgnoringCase("duplicate key")
                    .doesNotContainIgnoringCase("uk_release_notes_secret_detail")
                    // 既存ハンドラーの計画用メッセージ（リリース名・対象バージョンの重複）を流用しない
                    .doesNotContainIgnoringCase("same name and target version"));
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("変更内容が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（代替フロー3a・制約1）")
  void shouldRejectBlankChangesWithoutSaving() {
    // 空白の検査を権限・重複の確認の前後どちらで行っても、拒否されることだけを確かめる
    lenient()
        .when(releasePlanRepository.findById(RELEASE_PLAN_ID))
        .thenReturn(Optional.of(existingPlan()));
    lenient()
        .when(releasePlanningRoleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(true);
    lenient().when(releaseNoteRepository.existsByReleasePlanId(RELEASE_PLAN_ID)).thenReturn(false);
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(RELEASE_NOTE_ID);

    assertThatThrownBy(() -> service.execute(command(" ", KNOWN_ISSUES, UPGRADE_INSTRUCTIONS)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }
}
