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
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanStatus;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.agiloom.releaseManagement.spi.ReleaseUpdated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("リリース更新コマンドサービスの単体テスト（UC-AD-002）")
class UpdateReleaseCommandServiceTest {

  // 計画 ID・プロダクト ID・作成者・操作者の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(7001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);

  private static final String OLD_NAME = "2027年1月リリース";
  private static final String OLD_TARGET_VERSION = "1.2.0";
  private static final LocalDate OLD_PLANNED_DATE = LocalDate.of(2027, 1, 15);
  private static final String OLD_DEPENDENCIES = "認証基盤 2.0 のリリース後に実施する";
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String NEW_NAME = "2027年2月リリース";
  private static final String NEW_TARGET_VERSION = "1.3.0";
  private static final LocalDate NEW_PLANNED_DATE = LocalDate.of(2027, 2, 20);
  private static final String NEW_DEPENDENCIES = "決済基盤 3.1 のリリース後に実施する";

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 13, 10, 30);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private ReleasePlanRepository releasePlanRepository;
  @Mock private ReleasePlanningRoleCheck releasePlanningRoleCheck;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateReleaseCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new UpdateReleaseCommandService(
            releasePlanRepository, releasePlanningRoleCheck, eventPublisher, FIXED_CLOCK);
  }

  private static ReleasePlan existingPlan() {
    return ReleasePlan.plan(
        RELEASE_PLAN_ID,
        PRODUCT_ID,
        OLD_NAME,
        OLD_TARGET_VERSION,
        OLD_PLANNED_DATE,
        OLD_DEPENDENCIES,
        CREATED_BY,
        CREATED_AT);
  }

  private static UpdateReleaseCommand command(String name, @Nullable String dependencies) {
    return new UpdateReleaseCommand(
        RELEASE_PLAN_ID, name, NEW_TARGET_VERSION, NEW_PLANNED_DATE, dependencies, ACTOR_ID);
  }

  private static UpdateReleaseCommand command() {
    return command(NEW_NAME, NEW_DEPENDENCIES);
  }

  private void givenExisting() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.of(existingPlan()));
  }

  private void givenActorAllowed(boolean allowed) {
    when(releasePlanningRoleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(allowed);
  }

  private void givenUpdatable() {
    givenExisting();
    givenActorAllowed(true);
    when(releasePlanRepository.existsByProductIdAndNameAndTargetVersionAndIdNot(
            PRODUCT_ID, NEW_NAME, NEW_TARGET_VERSION, RELEASE_PLAN_ID))
        .thenReturn(false);
    when(releasePlanRepository.save(any(ReleasePlan.class))).thenAnswer(i -> i.getArgument(0));
  }

  private ReleasePlan savedPlan() {
    ArgumentCaptor<ReleasePlan> captor = ArgumentCaptor.forClass(ReleasePlan.class);
    verify(releasePlanRepository).save(captor.capture());
    return captor.getValue();
  }

  private ReleaseUpdated publishedEvent() {
    ArgumentCaptor<ReleaseUpdated> captor = ArgumentCaptor.forClass(ReleaseUpdated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(releasePlanRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("PO・開発者が更新したとき、リリース名・対象バージョン・計画日付・依存関係を新しい値、更新日時をClockの時刻にして保存し、IDを返す（基本フロー4〜6）")
  void shouldSaveUpdatedFields() {
    givenUpdatable();

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(RELEASE_PLAN_ID);
    ReleasePlan saved = savedPlan();
    assertThat(saved.getName()).isEqualTo(NEW_NAME);
    assertThat(saved.getTargetVersion()).isEqualTo(NEW_TARGET_VERSION);
    assertThat(saved.getPlannedDate()).isEqualTo(NEW_PLANNED_DATE);
    assertThat(saved.getDependencies()).isEqualTo(NEW_DEPENDENCIES);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("更新したとき、既存の計画を保存し、ID・プロダクトID・状態・作成者・作成日時は変えない（新しい計画を作らない）")
  void shouldKeepIdentityAndNonEditableFields() {
    givenUpdatable();

    service.execute(command());

    ReleasePlan saved = savedPlan();
    assertThat(saved.getId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(saved.getProductId()).isEqualTo(PRODUCT_ID);
    assertThat(saved.getStatus()).isEqualTo(ReleasePlanStatus.PLANNED);
    assertThat(saved.getCreatedBy()).isEqualTo(CREATED_BY);
    assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
  }

  @Test
  @DisplayName("権限は保存済みの計画のプロダクトIDと操作者で判定する（ACT-02・ACT-04）")
  void shouldCheckPermissionWithStoredProductId() {
    givenUpdatable();

    service.execute(command());

    verify(releasePlanningRoleCheck).isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID);
  }

  @Test
  @DisplayName("重複は、同じプロダクトで新しいリリース名・対象バージョンを持つ、自分以外の計画を対象に判定する（INF-AD-01 単一性）")
  void shouldCheckDuplicateExcludingItself() {
    givenUpdatable();

    service.execute(command());

    verify(releasePlanRepository)
        .existsByProductIdAndNameAndTargetVersionAndIdNot(
            PRODUCT_ID, NEW_NAME, NEW_TARGET_VERSION, RELEASE_PLAN_ID);
  }

  @Test
  @DisplayName("更新したとき、保存の後にReleaseUpdated（EVT-AD-002）を1回だけ発行する（後置条件）")
  void shouldPublishReleaseUpdatedAfterSave() {
    givenUpdatable();

    service.execute(command());

    InOrder order = inOrder(releasePlanRepository, eventPublisher);
    order.verify(releasePlanRepository).save(any(ReleasePlan.class));
    order.verify(eventPublisher).publishEvent(any(ReleaseUpdated.class));
    order.verifyNoMoreInteractions();
  }

  @Test
  @DisplayName("ReleaseUpdatedは、更新後の値・プロダクトID・更新者（操作者）・更新日時（Clockの時刻）を持つ（EVT-AD-002 属性）")
  void shouldPublishUpdatedValues() {
    givenUpdatable();

    service.execute(command());

    ReleaseUpdated event = publishedEvent();
    assertThat(event.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(event.productId()).isEqualTo(PRODUCT_ID);
    assertThat(event.name()).isEqualTo(NEW_NAME);
    assertThat(event.targetVersion()).isEqualTo(NEW_TARGET_VERSION);
    assertThat(event.plannedDate()).isEqualTo(NEW_PLANNED_DATE);
    assertThat(event.dependencies()).isEqualTo(NEW_DEPENDENCIES);
    assertThat(event.updatedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.updatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("空白だけの依存関係で更新したとき、保存とイベントの依存関係はどちらもnullになる（既存の依存関係は残らない）")
  void shouldClearDependenciesWithBlank() {
    givenUpdatable();

    service.execute(command(NEW_NAME, "  "));

    assertThat(savedPlan().getDependencies()).isNull();
    assertThat(publishedEvent().dependencies()).isNull();
  }

  @Test
  @DisplayName("計画が存在しないとき、EntityNotFoundExceptionとなり、権限の判定・保存・イベント発行をしない（前置条件）")
  void shouldRejectWhenReleasePlanNotFound() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(releasePlanningRoleCheck);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者が対象プロダクトのPO・開発者でないとき、権限エラーとなり、重複の判定・保存・イベント発行をしない（判定順: 403 → 409）")
  void shouldRejectWhenActorIsNotProductOwnerOrDeveloper() {
    givenExisting();
    givenActorAllowed(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(ReleasePlanPermissionDeniedException.class);
    verify(releasePlanRepository, never())
        .existsByProductIdAndNameAndTargetVersionAndIdNot(any(), any(), any(), any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("同じプロダクトの別の計画と同じリリース名・対象バージョンになるとき、IllegalStateExceptionとなり保存もイベント発行もしない（INF-AD-01 単一性）")
  void shouldRejectDuplicateWithAnotherPlan() {
    givenExisting();
    givenActorAllowed(true);
    when(releasePlanRepository.existsByProductIdAndNameAndTargetVersionAndIdNot(
            PRODUCT_ID, NEW_NAME, NEW_TARGET_VERSION, RELEASE_PLAN_ID))
        .thenReturn(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .isNotInstanceOf(ReleasePlanPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("リリース名が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（代替フロー4a）")
  void shouldRejectBlankNameWithoutSaving() {
    // 空白の検査を権限・重複の確認の前後どちらで行っても、拒否されることだけを確かめる
    lenient()
        .when(releasePlanRepository.findById(RELEASE_PLAN_ID))
        .thenReturn(Optional.of(existingPlan()));
    lenient()
        .when(releasePlanningRoleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(true);

    assertThatThrownBy(() -> service.execute(command(" ", NEW_DEPENDENCIES)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }
}
