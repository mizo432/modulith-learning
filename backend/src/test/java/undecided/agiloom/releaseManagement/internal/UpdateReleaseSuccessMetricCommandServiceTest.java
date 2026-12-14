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
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetricStatus;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetricUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標更新コマンドサービスの単体テスト（UC-AD-011）。
 *
 * <p>判定の順序は 計画の存在（404）→ 権限（403、PO のみ、BUC-AD-05 制約2）→ 計画に属する指標の存在（404）→ 終端状態（409）とする
 * （docs/plans/issue-784-plan.md）。保存の後に EVT-AD-008（{@link ReleaseSuccessMetricUpdated}）を 1 回だけ発行し、拒否した場合は
 * 保存もイベント発行もしないことを確かめる。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("成功指標更新コマンドサービスの単体テスト（UC-AD-011）")
class UpdateReleaseSuccessMetricCommandServiceTest {

  // 計画 ID・プロダクト ID・計画の作成者・指標の作成者・操作者・指標 ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId OTHER_RELEASE_PLAN_ID = SnowflakeId.of(9002L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId PLAN_CREATED_BY = SnowflakeId.of(7001L);
  private static final SnowflakeId METRIC_CREATED_BY = SnowflakeId.of(7501L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId METRIC_ID = SnowflakeId.of(9301L);

  private static final String RELEASE_NAME = "2027年1月リリース";
  private static final String TARGET_VERSION = "1.2.0";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);
  private static final LocalDateTime PLAN_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String NAME = "週次アクティブユーザー数";
  private static final String UNIT = "人";
  private static final long OLD_TARGET_VALUE = 1200L;
  private static final String OLD_MEASUREMENT_METHOD = "アクセスログから週ごとの一意なユーザー数を数える";
  private static final String OLD_MEASUREMENT_FREQUENCY = "WEEKLY";
  private static final LocalDateTime METRIC_CREATED_AT = LocalDateTime.of(2026, 12, 10, 9, 0);

  private static final long NEW_TARGET_VALUE = 1500L;
  private static final String NEW_MEASUREMENT_METHOD = "製品分析ツールの週次レポートの値を使う";
  private static final String NEW_MEASUREMENT_FREQUENCY = "EVERY_SPRINT";

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 14, 10, 30);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private ReleasePlanRepository releasePlanRepository;
  @Mock private ReleaseSuccessMetricRepository releaseSuccessMetricRepository;
  @Mock private ReleasePlanningRoleCheck releasePlanningRoleCheck;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateReleaseSuccessMetricCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new UpdateReleaseSuccessMetricCommandService(
            releasePlanRepository,
            releaseSuccessMetricRepository,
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

  private static ReleaseSuccessMetric metricOf(SnowflakeId releasePlanId) {
    return ReleaseSuccessMetric.define(
        METRIC_ID,
        releasePlanId,
        NAME,
        OLD_TARGET_VALUE,
        OLD_MEASUREMENT_METHOD,
        OLD_MEASUREMENT_FREQUENCY,
        UNIT,
        METRIC_CREATED_BY,
        METRIC_CREATED_AT);
  }

  private static ReleaseSuccessMetric definedMetric() {
    return metricOf(RELEASE_PLAN_ID);
  }

  /** 指定した状態の成功指標。状態の遷移は UC-AD-011 の範囲外のため、フィールドを直接設定する。 */
  private static ReleaseSuccessMetric metricIn(ReleaseSuccessMetricStatus status) {
    ReleaseSuccessMetric metric = definedMetric();
    ReflectionTestUtils.setField(metric, "status", status);
    return metric;
  }

  private static UpdateReleaseSuccessMetricCommand command(
      long targetValue, String measurementMethod, String measurementFrequency) {
    return new UpdateReleaseSuccessMetricCommand(
        RELEASE_PLAN_ID,
        METRIC_ID,
        targetValue,
        measurementMethod,
        measurementFrequency,
        ACTOR_ID);
  }

  private static UpdateReleaseSuccessMetricCommand command() {
    return command(NEW_TARGET_VALUE, NEW_MEASUREMENT_METHOD, NEW_MEASUREMENT_FREQUENCY);
  }

  private void givenPlanExists() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.of(existingPlan()));
  }

  private void givenActorIsProductOwner(boolean productOwner) {
    when(releasePlanningRoleCheck.isProductOwner(PRODUCT_ID, ACTOR_ID)).thenReturn(productOwner);
  }

  private void givenMetric(@Nullable ReleaseSuccessMetric metric) {
    when(releaseSuccessMetricRepository.findByIdAndReleasePlanId(METRIC_ID, RELEASE_PLAN_ID))
        .thenReturn(Optional.ofNullable(metric));
  }

  private void givenSaveSucceeds() {
    when(releaseSuccessMetricRepository.saveAndFlush(any(ReleaseSuccessMetric.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  private void givenUpdatable(ReleaseSuccessMetric metric) {
    givenPlanExists();
    givenActorIsProductOwner(true);
    givenMetric(metric);
    givenSaveSucceeds();
  }

  private void givenUpdatable() {
    givenUpdatable(definedMetric());
  }

  private ReleaseSuccessMetric savedMetric() {
    ArgumentCaptor<ReleaseSuccessMetric> captor =
        ArgumentCaptor.forClass(ReleaseSuccessMetric.class);
    verify(releaseSuccessMetricRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private ReleaseSuccessMetricUpdated publishedEvent() {
    ArgumentCaptor<ReleaseSuccessMetricUpdated> captor =
        ArgumentCaptor.forClass(ReleaseSuccessMetricUpdated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(releaseSuccessMetricRepository, never()).saveAndFlush(any());
    verify(releaseSuccessMetricRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  private static void assertMetricUnchanged(ReleaseSuccessMetric metric) {
    assertThat(metric.getTargetValue()).isEqualTo(OLD_TARGET_VALUE);
    assertThat(metric.getMeasurementMethod()).isEqualTo(OLD_MEASUREMENT_METHOD);
    assertThat(metric.getMeasurementFrequency()).isEqualTo(OLD_MEASUREMENT_FREQUENCY);
    assertThat(metric.getUpdatedAt()).isEqualTo(METRIC_CREATED_AT);
  }

  // ---- 正常系（基本フロー4〜6、後置条件） ----

  @Test
  @DisplayName("POが更新したとき、計画に属する指標の目標値・測定方法・測定頻度をClockの時刻で更新して保存し、指標IDを返す（基本フロー4〜6）")
  void shouldSaveUpdatedMetric() {
    givenUpdatable();

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(METRIC_ID);
    ReleaseSuccessMetric saved = savedMetric();
    assertThat(saved.getId()).isEqualTo(METRIC_ID);
    assertThat(saved.getTargetValue()).isEqualTo(NEW_TARGET_VALUE);
    assertThat(saved.getMeasurementMethod()).isEqualTo(NEW_MEASUREMENT_METHOD);
    assertThat(saved.getMeasurementFrequency()).isEqualTo(NEW_MEASUREMENT_FREQUENCY);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("更新しても、計画ID・指標名・単位・状態・作成者（操作者で上書きしない）・作成日時は変わらない（U1・U4・U6）")
  void shouldKeepNonEditableFields() {
    givenUpdatable();

    service.execute(command());

    ReleaseSuccessMetric saved = savedMetric();
    assertThat(saved.getReleasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(saved.getName()).isEqualTo(NAME);
    assertThat(saved.getUnit()).isEqualTo(UNIT);
    assertThat(saved.getStatus()).isEqualTo(ReleaseSuccessMetricStatus.DEFINED);
    assertThat(saved.getCreatedBy()).isEqualTo(METRIC_CREATED_BY);
    assertThat(saved.getCreatedAt()).isEqualTo(METRIC_CREATED_AT);
  }

  @Test
  @DisplayName("未達成（終端状態でない）の指標は更新でき、状態は未達成のまま（U1・U2）")
  void shouldUpdateNotAchievedMetric() {
    givenUpdatable(metricIn(ReleaseSuccessMetricStatus.NOT_ACHIEVED));

    service.execute(command());

    ReleaseSuccessMetric saved = savedMetric();
    assertThat(saved.getTargetValue()).isEqualTo(NEW_TARGET_VALUE);
    assertThat(saved.getStatus()).isEqualTo(ReleaseSuccessMetricStatus.NOT_ACHIEVED);
  }

  @Test
  @DisplayName("権限は保存済みの計画のプロダクトIDと操作者で、POかどうかだけを判定する（BUC-AD-05 制約2、開発者を含めない）")
  void shouldCheckProductOwnerWithStoredProductId() {
    givenUpdatable();

    service.execute(command());

    verify(releasePlanningRoleCheck).isProductOwner(PRODUCT_ID, ACTOR_ID);
    verify(releasePlanningRoleCheck, never()).isProductOwnerOrDeveloper(any(), any());
  }

  @Test
  @DisplayName("成功指標は、指標IDとパスの計画IDの組で取得する（別の計画の指標を更新しない）")
  void shouldLookUpMetricByIdAndReleasePlanId() {
    givenUpdatable();

    service.execute(command());

    verify(releaseSuccessMetricRepository).findByIdAndReleasePlanId(METRIC_ID, RELEASE_PLAN_ID);
  }

  @Test
  @DisplayName("更新したとき、保存の後にReleaseSuccessMetricUpdated（EVT-AD-008）を1回だけ発行する（後置条件）")
  void shouldPublishUpdatedAfterSave() {
    givenUpdatable();

    service.execute(command());

    InOrder order = inOrder(releaseSuccessMetricRepository, eventPublisher);
    order.verify(releaseSuccessMetricRepository).saveAndFlush(any(ReleaseSuccessMetric.class));
    order.verify(eventPublisher).publishEvent(any(ReleaseSuccessMetricUpdated.class));
    order.verifyNoMoreInteractions();
  }

  @Test
  @DisplayName("ReleaseSuccessMetricUpdatedは、指標ID・計画ID・更新後の目標値・測定方法・測定頻度・更新者（操作者）・更新日時（Clockの時刻）を持つ（EVT-AD-008、U5）")
  void shouldPublishUpdatedValues() {
    givenUpdatable();

    service.execute(command());

    ReleaseSuccessMetricUpdated event = publishedEvent();
    assertThat(event.successMetricId()).isEqualTo(METRIC_ID);
    assertThat(event.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(event.targetValue()).isEqualTo(NEW_TARGET_VALUE);
    assertThat(event.measurementMethod()).isEqualTo(NEW_MEASUREMENT_METHOD);
    assertThat(event.measurementFrequency()).isEqualTo(NEW_MEASUREMENT_FREQUENCY);
    assertThat(event.updatedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.updatedAt()).isEqualTo(FIXED_TIME);
  }

  // ---- 前置条件・権限 ----

  @Test
  @DisplayName("計画が存在しないとき、EntityNotFoundExceptionとなり、権限の判定・指標の取得・保存・イベント発行をしない")
  void shouldRejectWhenReleasePlanNotFound() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(releasePlanningRoleCheck);
    verify(releaseSuccessMetricRepository, never()).findByIdAndReleasePlanId(any(), any());
    verify(releaseSuccessMetricRepository, never()).findById(any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者が計画のプロダクトのPOでないとき、権限エラーとなり、指標の取得・保存・イベント発行をしない（判定順: 403 → 指標の404）")
  void shouldRejectWhenActorIsNotProductOwner() {
    givenPlanExists();
    givenActorIsProductOwner(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(ReleasePlanPermissionDeniedException.class);
    verify(releaseSuccessMetricRepository, never()).findByIdAndReleasePlanId(any(), any());
    verify(releaseSuccessMetricRepository, never()).findById(any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("計画に指定した成功指標がないとき、EntityNotFoundExceptionとなり保存もイベント発行もしない（前置条件2）")
  void shouldRejectWhenMetricNotFound() {
    givenPlanExists();
    givenActorIsProductOwner(true);
    givenMetric(null);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class)
        .satisfies(e -> assertThat(e.getMessage()).containsIgnoringCase("success metric"));
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("指標が別の計画に属するとき、EntityNotFoundExceptionとなり、その指標を書き換えず保存もイベント発行もしない")
  void shouldRejectMetricOfAnotherPlan() {
    givenPlanExists();
    givenActorIsProductOwner(true);
    ReleaseSuccessMetric ofAnotherPlan = metricOf(OTHER_RELEASE_PLAN_ID);
    // ID だけで取得した場合は別の計画の指標が見つかる状態にし、計画との所属を確かめない誤りを検出する
    lenient()
        .when(releaseSuccessMetricRepository.findById(METRIC_ID))
        .thenReturn(Optional.of(ofAnotherPlan));
    lenient()
        .when(releaseSuccessMetricRepository.findByIdAndReleasePlanId(METRIC_ID, RELEASE_PLAN_ID))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    assertNothingSavedOrPublished();
    assertMetricUnchanged(ofAnotherPlan);
  }

  // ---- 終端状態（達成）は完全に不変 ----

  @Test
  @DisplayName("達成（終端状態）の指標を更新したとき、IllegalStateExceptionとなり、値を変えず保存もイベント発行もしない（U2）")
  void shouldRejectWhenMetricIsAchieved() {
    givenPlanExists();
    givenActorIsProductOwner(true);
    ReleaseSuccessMetric achieved = metricIn(ReleaseSuccessMetricStatus.ACHIEVED);
    givenMetric(achieved);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .isNotInstanceOf(ReleasePlanPermissionDeniedException.class);
    assertNothingSavedOrPublished();
    assertMetricUnchanged(achieved);
    assertThat(achieved.getStatus()).isEqualTo(ReleaseSuccessMetricStatus.ACHIEVED);
  }

  // ---- 同時の更新（楽観ロック） ----

  @Test
  @DisplayName("同時の更新で保存時に楽観ロックに失敗したとき、IllegalStateException（409）に変換し、計画用のメッセージやDBのメッセージを含めず、イベントを発行しない")
  void shouldConvertOptimisticLockFailureToConflict() {
    givenPlanExists();
    givenActorIsProductOwner(true);
    givenMetric(definedMetric());
    String ormMessage = "Row was updated or deleted by another transaction: secret_detail";
    when(releaseSuccessMetricRepository.saveAndFlush(any(ReleaseSuccessMetric.class)))
        .thenThrow(new OptimisticLockingFailureException(ormMessage));

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .satisfies(
            e ->
                assertThat(e.getMessage())
                    .containsIgnoringCase("success metric")
                    .doesNotContainIgnoringCase("secret_detail")
                    // 既存ハンドラーの計画用メッセージを流用しない
                    .doesNotContainIgnoringCase("release plan"));
    verifyNoInteractions(eventPublisher);
  }

  // ---- 入力の検証（ドメイン） ----

  @Test
  @DisplayName("目標値が0のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（UC 制約2）")
  void shouldRejectZeroTargetValueWithoutSaving() {
    givenPlanExists();
    givenActorIsProductOwner(true);
    ReleaseSuccessMetric metric = definedMetric();
    givenMetric(metric);

    assertThatThrownBy(
            () ->
                service.execute(command(0L, NEW_MEASUREMENT_METHOD, NEW_MEASUREMENT_FREQUENCY)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
    assertMetricUnchanged(metric);
  }

  @Test
  @DisplayName("測定方法が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（代替フロー4a・制約1）")
  void shouldRejectBlankMeasurementMethodWithoutSaving() {
    givenPlanExists();
    givenActorIsProductOwner(true);
    ReleaseSuccessMetric metric = definedMetric();
    givenMetric(metric);

    assertThatThrownBy(
            () -> service.execute(command(NEW_TARGET_VALUE, " ", NEW_MEASUREMENT_FREQUENCY)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
    assertMetricUnchanged(metric);
  }
}
