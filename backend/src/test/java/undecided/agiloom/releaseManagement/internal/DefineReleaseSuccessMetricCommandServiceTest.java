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
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetricDefined;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetricStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 成功指標定義コマンドサービスの単体テスト（UC-AD-010）。
 *
 * <p>判定は計画の存在（404）→ 権限（403、PO のみ、BUC-AD-05 制約2）→ 同一性（409、同じ計画で同じ指標名、INF-AD-05 同一性）の順。
 * 保存の後に EVT-AD-007（{@link ReleaseSuccessMetricDefined}）を 1 回だけ発行し、拒否したときは保存も発行もしない。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("成功指標定義コマンドサービスの単体テスト（UC-AD-010）")
class DefineReleaseSuccessMetricCommandServiceTest {

  // 計画 ID・プロダクト ID・計画の作成者・操作者・指標 ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId PLAN_CREATED_BY = SnowflakeId.of(7001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId METRIC_ID = SnowflakeId.of(9301L);

  private static final String RELEASE_NAME = "2027年1月リリース";
  private static final String TARGET_VERSION = "1.2.0";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);
  private static final LocalDateTime PLAN_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String NAME = "週次アクティブユーザー数";
  private static final long TARGET_VALUE = 1200L;
  private static final String MEASUREMENT_METHOD = "アクセスログから週ごとの一意なユーザー数を数える";
  private static final String MEASUREMENT_FREQUENCY = "WEEKLY";
  private static final String UNIT = "人";

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 14, 10, 30);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private ReleasePlanRepository releasePlanRepository;
  @Mock private ReleaseSuccessMetricRepository releaseSuccessMetricRepository;
  @Mock private ReleasePlanningRoleCheck releasePlanningRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private DefineReleaseSuccessMetricCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new DefineReleaseSuccessMetricCommandService(
            releasePlanRepository,
            releaseSuccessMetricRepository,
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

  private static DefineReleaseSuccessMetricCommand command(
      String name, long targetValue, String measurementMethod) {
    return new DefineReleaseSuccessMetricCommand(
        RELEASE_PLAN_ID,
        name,
        targetValue,
        measurementMethod,
        MEASUREMENT_FREQUENCY,
        UNIT,
        ACTOR_ID);
  }

  private static DefineReleaseSuccessMetricCommand command() {
    return command(NAME, TARGET_VALUE, MEASUREMENT_METHOD);
  }

  private void givenExisting() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.of(existingPlan()));
  }

  private void givenActorIsProductOwner(boolean productOwner) {
    when(releasePlanningRoleCheck.isProductOwner(PRODUCT_ID, ACTOR_ID)).thenReturn(productOwner);
  }

  private void givenNameExists(boolean exists) {
    when(releaseSuccessMetricRepository.existsByReleasePlanIdAndName(RELEASE_PLAN_ID, NAME))
        .thenReturn(exists);
  }

  private void givenDefinable() {
    givenExisting();
    givenActorIsProductOwner(true);
    givenNameExists(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(METRIC_ID);
    when(releaseSuccessMetricRepository.saveAndFlush(any(ReleaseSuccessMetric.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  private ReleaseSuccessMetric savedMetric() {
    ArgumentCaptor<ReleaseSuccessMetric> captor =
        ArgumentCaptor.forClass(ReleaseSuccessMetric.class);
    verify(releaseSuccessMetricRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private ReleaseSuccessMetricDefined publishedEvent() {
    ArgumentCaptor<ReleaseSuccessMetricDefined> captor =
        ArgumentCaptor.forClass(ReleaseSuccessMetricDefined.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(releaseSuccessMetricRepository, never()).saveAndFlush(any());
    verify(releaseSuccessMetricRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("POが定義したとき、Snowflake IDで採番し、入力内容・計画ID・操作者を作成者・Clockの時刻で定義済として保存してIDを返す（基本フロー4・5）")
  void shouldSaveDefinedMetric() {
    givenDefinable();

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(METRIC_ID);
    ReleaseSuccessMetric saved = savedMetric();
    assertThat(saved.getId()).isEqualTo(METRIC_ID);
    assertThat(saved.getReleasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(saved.getName()).isEqualTo(NAME);
    assertThat(saved.getTargetValue()).isEqualTo(TARGET_VALUE);
    assertThat(saved.getMeasurementMethod()).isEqualTo(MEASUREMENT_METHOD);
    assertThat(saved.getMeasurementFrequency()).isEqualTo(MEASUREMENT_FREQUENCY);
    assertThat(saved.getUnit()).isEqualTo(UNIT);
    assertThat(saved.getStatus()).isEqualTo(ReleaseSuccessMetricStatus.DEFINED);
    assertThat(saved.getCreatedBy()).isEqualTo(ACTOR_ID);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("権限は保存済みの計画のプロダクトIDと操作者で、PO であるかによって判定する（BUC-AD-05 制約2）")
  void shouldCheckProductOwnerWithStoredProductId() {
    givenDefinable();

    service.execute(command());

    verify(releasePlanningRoleCheck).isProductOwner(PRODUCT_ID, ACTOR_ID);
  }

  @Test
  @DisplayName("PO・開発者の判定がtrueでも、POでなければ権限エラーとなる（開発者は定義できない、BUC-AD-05 制約2）")
  void shouldRejectDeveloperEvenIfProductOwnerOrDeveloper() {
    givenExisting();
    lenient()
        .when(releasePlanningRoleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(true);
    lenient().when(releasePlanningRoleCheck.isDeveloper(PRODUCT_ID, ACTOR_ID)).thenReturn(true);
    givenActorIsProductOwner(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(ReleasePlanPermissionDeniedException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("定義したとき、保存の後にReleaseSuccessMetricDefined（EVT-AD-007）を1回だけ発行する（後置条件）")
  void shouldPublishDefinedAfterSave() {
    givenDefinable();

    service.execute(command());

    InOrder order = inOrder(releaseSuccessMetricRepository, eventPublisher);
    order.verify(releaseSuccessMetricRepository).saveAndFlush(any(ReleaseSuccessMetric.class));
    order.verify(eventPublisher).publishEvent(any(ReleaseSuccessMetricDefined.class));
    order.verifyNoMoreInteractions();
  }

  @Test
  @DisplayName("ReleaseSuccessMetricDefinedは、指標ID・計画ID・指標名・目標値・測定方法・測定頻度・単位・作成者（操作者）・作成日時（Clockの時刻）を持つ（EVT-AD-007 属性）")
  void shouldPublishDefinedValues() {
    givenDefinable();

    service.execute(command());

    ReleaseSuccessMetricDefined event = publishedEvent();
    assertThat(event.successMetricId()).isEqualTo(METRIC_ID);
    assertThat(event.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(event.name()).isEqualTo(NAME);
    assertThat(event.targetValue()).isEqualTo(TARGET_VALUE);
    assertThat(event.measurementMethod()).isEqualTo(MEASUREMENT_METHOD);
    assertThat(event.measurementFrequency()).isEqualTo(MEASUREMENT_FREQUENCY);
    assertThat(event.unit()).isEqualTo(UNIT);
    assertThat(event.createdBy()).isEqualTo(ACTOR_ID);
    assertThat(event.createdAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("計画が存在しないとき、EntityNotFoundExceptionとなり、権限・重複の判定、保存、イベント発行をしない（判定順: 404が先）")
  void shouldRejectWhenReleasePlanNotFound() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(releasePlanningRoleCheck);
    verify(releaseSuccessMetricRepository, never()).existsByReleasePlanIdAndName(any(), any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者が計画のプロダクトのPOでないとき、同じ指標名があっても権限エラーとなり、重複の判定・保存・イベント発行をしない（判定順: 403 → 409）")
  void shouldRejectWhenActorIsNotProductOwner() {
    givenExisting();
    givenActorIsProductOwner(false);
    lenient()
        .when(releaseSuccessMetricRepository.existsByReleasePlanIdAndName(RELEASE_PLAN_ID, NAME))
        .thenReturn(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(ReleasePlanPermissionDeniedException.class);
    verify(releaseSuccessMetricRepository, never()).existsByReleasePlanIdAndName(any(), any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("同じ計画に同じ指標名の成功指標があるとき、IllegalStateExceptionとなり保存もイベント発行もしない（INF-AD-05 同一性）")
  void shouldRejectWhenSameNameExists() {
    givenExisting();
    givenActorIsProductOwner(true);
    givenNameExists(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .isNotInstanceOf(ReleasePlanPermissionDeniedException.class)
        .satisfies(
            e ->
                assertThat(e.getMessage())
                    // 既存ハンドラーの計画用メッセージ（リリース名・対象バージョンの重複）を流用しない
                    .doesNotContainIgnoringCase("same name and target version")
                    .doesNotContainIgnoringCase("Release plan already exists"));
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("同時の定義で保存時に一意制約に違反したとき、IllegalStateException（409）に変換し、DBのメッセージを含めず、イベントを発行しない")
  void shouldConvertUniqueViolationToConflict() {
    givenExisting();
    givenActorIsProductOwner(true);
    givenNameExists(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(METRIC_ID);
    String dbMessage =
        "duplicate key value violates unique constraint uk_release_success_metrics_secret_detail";
    when(releaseSuccessMetricRepository.saveAndFlush(any(ReleaseSuccessMetric.class)))
        .thenThrow(new DataIntegrityViolationException(dbMessage));

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .satisfies(
            e ->
                assertThat(e.getMessage())
                    .doesNotContainIgnoringCase("duplicate key")
                    .doesNotContainIgnoringCase("uk_release_success_metrics_secret_detail")
                    .doesNotContainIgnoringCase("same name and target version"));
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("測定方法が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（代替フロー3a・制約1）")
  void shouldRejectBlankMeasurementMethodWithoutSaving() {
    givenLenientDefinable();

    assertThatThrownBy(() -> service.execute(command(NAME, TARGET_VALUE, " ")))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("目標値が0のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（制約2）")
  void shouldRejectZeroTargetValueWithoutSaving() {
    givenLenientDefinable();

    assertThatThrownBy(() -> service.execute(command(NAME, 0L, MEASUREMENT_METHOD)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  /** 入力の検査を権限・重複の確認の前後どちらで行っても、拒否されることだけを確かめるための用意。 */
  private void givenLenientDefinable() {
    lenient()
        .when(releasePlanRepository.findById(RELEASE_PLAN_ID))
        .thenReturn(Optional.of(existingPlan()));
    lenient().when(releasePlanningRoleCheck.isProductOwner(PRODUCT_ID, ACTOR_ID)).thenReturn(true);
    lenient()
        .when(releaseSuccessMetricRepository.existsByReleasePlanIdAndName(RELEASE_PLAN_ID, NAME))
        .thenReturn(false);
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(METRIC_ID);
  }
}
