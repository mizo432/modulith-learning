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

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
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
import undecided.agiloom.releaseManagement.spi.ReleasePlanned;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("リリース計画コマンドサービスの単体テスト（UC-AD-001）")
class PlanReleaseCommandServiceTest {

  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  // プロダクト ID・操作者 ID・計画 ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final String NAME = "2027年1月リリース";
  private static final String TARGET_VERSION = "1.2.0";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);
  private static final String DEPENDENCIES = "認証基盤 2.0 のリリース後に実施する";
  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 13, 10, 30);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private ReleasePlanRepository releasePlanRepository;
  @Mock private ReleasePlanningRoleCheck releasePlanningRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private PlanReleaseCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new PlanReleaseCommandService(
            releasePlanRepository,
            releasePlanningRoleCheck,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private static PlanReleaseCommand command(@Nullable String dependencies) {
    return new PlanReleaseCommand(
        PRODUCT_ID, NAME, TARGET_VERSION, PLANNED_DATE, dependencies, ACTOR_ID);
  }

  private static PlanReleaseCommand command() {
    return command(DEPENDENCIES);
  }

  private void givenActorAllowed(boolean allowed) {
    when(releasePlanningRoleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(allowed);
  }

  private void givenPlannable() {
    givenActorAllowed(true);
    when(releasePlanRepository.existsByProductIdAndNameAndTargetVersion(
            PRODUCT_ID, NAME, TARGET_VERSION))
        .thenReturn(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(RELEASE_PLAN_ID);
    when(releasePlanRepository.save(any(ReleasePlan.class))).thenAnswer(i -> i.getArgument(0));
  }

  private ReleasePlan savedPlan() {
    ArgumentCaptor<ReleasePlan> captor = ArgumentCaptor.forClass(ReleasePlan.class);
    verify(releasePlanRepository).save(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(releasePlanRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("PO・開発者が計画したとき、Snowflake IDで採番し、計画中・操作者を作成者・Clockの時刻で保存してIDを返す（基本フロー5）")
  void shouldSavePlannedReleasePlan() {
    givenPlannable();

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(RELEASE_PLAN_ID);
    ReleasePlan saved = savedPlan();
    assertThat(saved.getId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(saved.getProductId()).isEqualTo(PRODUCT_ID);
    assertThat(saved.getName()).isEqualTo(NAME);
    assertThat(saved.getTargetVersion()).isEqualTo(TARGET_VERSION);
    assertThat(saved.getPlannedDate()).isEqualTo(PLANNED_DATE);
    assertThat(saved.getDependencies()).isEqualTo(DEPENDENCIES);
    assertThat(saved.getStatus()).isEqualTo(ReleasePlanStatus.PLANNED);
    assertThat(saved.getCreatedBy()).isEqualTo(ACTOR_ID);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("依存関係を省略して計画したとき、依存関係なしで保存する（依存関係は任意）")
  void shouldSaveWithoutDependencies() {
    givenPlannable();

    service.execute(command(null));

    assertThat(savedPlan().getDependencies()).isNull();
  }

  @Test
  @DisplayName("計画したとき、保存の後にReleasePlanned（EVT-AD-001）を1回発行する（後置条件）")
  void shouldPublishReleasePlannedAfterSave() {
    givenPlannable();

    service.execute(command());

    InOrder order = inOrder(releasePlanRepository, eventPublisher);
    order.verify(releasePlanRepository).save(any(ReleasePlan.class));
    ArgumentCaptor<ReleasePlanned> captor = ArgumentCaptor.forClass(ReleasePlanned.class);
    order.verify(eventPublisher).publishEvent(captor.capture());
    order.verifyNoMoreInteractions();
    ReleasePlanned event = captor.getValue();
    assertThat(event.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(event.name()).isEqualTo(NAME);
    assertThat(event.targetVersion()).isEqualTo(TARGET_VERSION);
    assertThat(event.plannedDate()).isEqualTo(PLANNED_DATE);
    assertThat(event.dependencies()).isEqualTo(DEPENDENCIES);
    assertThat(event.createdBy()).isEqualTo(ACTOR_ID);
    assertThat(event.createdAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("空白だけの依存関係で計画したとき、保存とイベントの依存関係はどちらもnullになる（保存値とイベントが同じ値を持つ）")
  void shouldUseNormalizedDependenciesInEvent() {
    givenPlannable();

    service.execute(command("  "));

    assertThat(savedPlan().getDependencies()).isNull();
    ArgumentCaptor<ReleasePlanned> captor = ArgumentCaptor.forClass(ReleasePlanned.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue().dependencies()).isNull();
  }

  @Test
  @DisplayName("操作者が対象プロダクトのPO・開発者でないとき、権限エラーとなり保存もイベント発行もしない（ACT-02・ACT-04のみ）")
  void shouldRejectWhenActorIsNotProductOwnerOrDeveloper() {
    givenActorAllowed(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(ReleasePlanPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("権限のない操作者には、重複の有無を確かめる前に権限エラーを返す（判定順: 403 → 409）")
  void shouldCheckPermissionBeforeDuplicate() {
    givenActorAllowed(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(ReleasePlanPermissionDeniedException.class);
    verifyNoInteractions(releasePlanRepository);
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("同じプロダクトに同じリリース名・対象バージョンの計画があるとき、IllegalStateExceptionとなり保存もイベント発行もしない（INF-AD-01 単一性）")
  void shouldRejectDuplicatePlan() {
    givenActorAllowed(true);
    when(releasePlanRepository.existsByProductIdAndNameAndTargetVersion(
            PRODUCT_ID, NAME, TARGET_VERSION))
        .thenReturn(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .isNotInstanceOf(ReleasePlanPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("リリース名が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（代替フロー3a）")
  void shouldRejectBlankNameWithoutSaving() {
    // 空白の検査を権限の確認や採番の前後どちらで行っても、拒否されることだけを確かめる
    lenient()
        .when(releasePlanningRoleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(true);
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(RELEASE_PLAN_ID);
    PlanReleaseCommand blankName =
        new PlanReleaseCommand(PRODUCT_ID, " ", TARGET_VERSION, PLANNED_DATE, null, ACTOR_ID);

    assertThatThrownBy(() -> service.execute(blankName))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }
}
