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
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;
import undecided.agiloom.releaseManagement.spi.HypothesisVerificationStatus;
import undecided.agiloom.releaseManagement.spi.HypothesisVerified;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 仮説検証コマンドサービスの単体テスト（UC-AD-013）。
 *
 * <p>判定は計画の存在（404）→ 権限（403、PO または開発者、BUC-AD-06 制約2）→ 同一性（409、同じ計画で同じ仮説名、INF-AD-06
 * 同一性）の順。保存の後に EVT-AD-009（{@link HypothesisVerified}）を 1 回だけ発行し、拒否したときは保存も発行もしない
 * （docs/plans/issue-786-plan.md）。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("仮説検証コマンドサービスの単体テスト（UC-AD-013）")
class VerifyHypothesisCommandServiceTest {

  // 計画 ID・プロダクト ID・計画の作成者・操作者・仮説検証 ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId PLAN_CREATED_BY = SnowflakeId.of(7001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8001L);
  private static final SnowflakeId VERIFICATION_ID = SnowflakeId.of(9401L);

  private static final String RELEASE_NAME = "2027年1月リリース";
  private static final String TARGET_VERSION = "1.2.0";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);
  private static final LocalDateTime PLAN_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String HYPOTHESIS_NAME = "オンボーディング短縮仮説";
  private static final String HYPOTHESIS_CONTENT = "初回ログイン時のチュートリアルを短くすると、7日継続率が上がる";
  private static final String EXPECTED_RESULT = "7日継続率が10ポイント上がる";
  private static final String VERIFICATION_RESULT = "7日継続率は12ポイント上がった";

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 15, 10, 30);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private ReleasePlanRepository releasePlanRepository;
  @Mock private HypothesisVerificationRepository hypothesisVerificationRepository;
  @Mock private ReleasePlanningRoleCheck releasePlanningRoleCheck;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private VerifyHypothesisCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new VerifyHypothesisCommandService(
            releasePlanRepository,
            hypothesisVerificationRepository,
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

  private static VerifyHypothesisCommand command(
      String hypothesisContent, String expectedResult, @Nullable String verificationResult) {
    return new VerifyHypothesisCommand(
        RELEASE_PLAN_ID,
        HYPOTHESIS_NAME,
        hypothesisContent,
        expectedResult,
        verificationResult,
        ACTOR_ID);
  }

  private static VerifyHypothesisCommand command() {
    return command(HYPOTHESIS_CONTENT, EXPECTED_RESULT, null);
  }

  private void givenExisting() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.of(existingPlan()));
  }

  private void givenActorIsProductOwnerOrDeveloper(boolean allowed) {
    when(releasePlanningRoleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(allowed);
  }

  private void givenNameExists(boolean exists) {
    when(hypothesisVerificationRepository.existsByReleasePlanIdAndHypothesisName(
            RELEASE_PLAN_ID, HYPOTHESIS_NAME))
        .thenReturn(exists);
  }

  private void givenRecordable() {
    givenExisting();
    givenActorIsProductOwnerOrDeveloper(true);
    givenNameExists(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(VERIFICATION_ID);
    when(hypothesisVerificationRepository.saveAndFlush(any(HypothesisVerification.class)))
        .thenAnswer(i -> i.getArgument(0));
  }

  private HypothesisVerification savedVerification() {
    ArgumentCaptor<HypothesisVerification> captor =
        ArgumentCaptor.forClass(HypothesisVerification.class);
    verify(hypothesisVerificationRepository).saveAndFlush(captor.capture());
    return captor.getValue();
  }

  private HypothesisVerified publishedEvent() {
    ArgumentCaptor<HypothesisVerified> captor = ArgumentCaptor.forClass(HypothesisVerified.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    verify(hypothesisVerificationRepository, never()).saveAndFlush(any());
    verify(hypothesisVerificationRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("検証結果なしで記録したとき、Snowflake IDで採番し、入力内容・計画ID・操作者を作成者・Clockの時刻で検証中として保存してIDを返す（基本フロー4・5）")
  void shouldSaveInProgressVerification() {
    givenRecordable();

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(VERIFICATION_ID);
    HypothesisVerification saved = savedVerification();
    assertThat(saved.getId()).isEqualTo(VERIFICATION_ID);
    assertThat(saved.getReleasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(saved.getHypothesisName()).isEqualTo(HYPOTHESIS_NAME);
    assertThat(saved.getHypothesisContent()).isEqualTo(HYPOTHESIS_CONTENT);
    assertThat(saved.getExpectedResult()).isEqualTo(EXPECTED_RESULT);
    assertThat(saved.getVerificationResult()).isNull();
    assertThat(saved.getStatus()).isEqualTo(HypothesisVerificationStatus.IN_PROGRESS);
    assertThat(saved.getCreatedBy()).isEqualTo(ACTOR_ID);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("検証結果ありで記録したとき、検証結果を持つ検証完了として保存する（H4）")
  void shouldSaveCompletedVerificationWithResult() {
    givenRecordable();

    service.execute(command(HYPOTHESIS_CONTENT, EXPECTED_RESULT, VERIFICATION_RESULT));

    HypothesisVerification saved = savedVerification();
    assertThat(saved.getVerificationResult()).isEqualTo(VERIFICATION_RESULT);
    assertThat(saved.getStatus()).isEqualTo(HypothesisVerificationStatus.COMPLETED);
  }

  @Test
  @DisplayName("権限は保存済みの計画のプロダクトIDと操作者で、PO または開発者であるかによって判定する（BUC-AD-06 制約2）")
  void shouldCheckProductOwnerOrDeveloperWithStoredProductId() {
    givenRecordable();

    service.execute(command());

    verify(releasePlanningRoleCheck).isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID);
  }

  @Test
  @DisplayName("POの判定がfalseでも、PO または開発者であれば記録できる（開発者も記録できる、BUC-AD-06 制約2）")
  void shouldAllowDeveloperWhoIsNotProductOwner() {
    givenRecordable();
    lenient().when(releasePlanningRoleCheck.isProductOwner(PRODUCT_ID, ACTOR_ID)).thenReturn(false);

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(VERIFICATION_ID);
  }

  @Test
  @DisplayName("開発者の判定がfalseでも、PO または開発者であれば記録できる（PO も記録できる、BUC-AD-06 制約2）")
  void shouldAllowProductOwnerWhoIsNotDeveloper() {
    givenRecordable();
    lenient().when(releasePlanningRoleCheck.isDeveloper(PRODUCT_ID, ACTOR_ID)).thenReturn(false);

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(VERIFICATION_ID);
  }

  @Test
  @DisplayName("記録したとき、保存の後にHypothesisVerified（EVT-AD-009）を1回だけ発行する（後置条件）")
  void shouldPublishVerifiedAfterSave() {
    givenRecordable();

    service.execute(command());

    InOrder order = inOrder(hypothesisVerificationRepository, eventPublisher);
    order.verify(hypothesisVerificationRepository).saveAndFlush(any(HypothesisVerification.class));
    order.verify(eventPublisher).publishEvent(any(HypothesisVerified.class));
    order.verifyNoMoreInteractions();
  }

  @Test
  @DisplayName("HypothesisVerifiedは、仮説検証ID・計画ID・仮説名・仮説内容・期待結果・検証結果・状態・作成者（操作者）・作成日時（Clockの時刻）を持つ（EVT-AD-009 属性）")
  void shouldPublishVerifiedValues() {
    givenRecordable();

    service.execute(command(HYPOTHESIS_CONTENT, EXPECTED_RESULT, VERIFICATION_RESULT));

    HypothesisVerified event = publishedEvent();
    assertThat(event.hypothesisVerificationId()).isEqualTo(VERIFICATION_ID);
    assertThat(event.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(event.hypothesisName()).isEqualTo(HYPOTHESIS_NAME);
    assertThat(event.hypothesisContent()).isEqualTo(HYPOTHESIS_CONTENT);
    assertThat(event.expectedResult()).isEqualTo(EXPECTED_RESULT);
    assertThat(event.verificationResult()).isEqualTo(VERIFICATION_RESULT);
    assertThat(event.status()).isEqualTo(HypothesisVerificationStatus.COMPLETED);
    assertThat(event.createdBy()).isEqualTo(ACTOR_ID);
    assertThat(event.createdAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("検証結果なしで記録したとき、HypothesisVerifiedの検証結果はnull・状態は検証中になる（保存した値を発行する）")
  void shouldPublishInProgressWithoutResult() {
    givenRecordable();

    service.execute(command());

    HypothesisVerified event = publishedEvent();
    assertThat(event.verificationResult()).isNull();
    assertThat(event.status()).isEqualTo(HypothesisVerificationStatus.IN_PROGRESS);
  }

  @Test
  @DisplayName("計画が存在しないとき、EntityNotFoundExceptionとなり、権限・重複の判定、保存、イベント発行をしない（判定順: 404が先）")
  void shouldRejectWhenReleasePlanNotFound() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(releasePlanningRoleCheck);
    verify(hypothesisVerificationRepository, never())
        .existsByReleasePlanIdAndHypothesisName(any(), any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者が計画のプロダクトのPOでも開発者でもないとき、同じ仮説名があっても権限エラーとなり、重複の判定・保存・イベント発行をしない（判定順: 403 → 409）")
  void shouldRejectWhenActorIsNeitherProductOwnerNorDeveloper() {
    givenExisting();
    givenActorIsProductOwnerOrDeveloper(false);
    lenient()
        .when(
            hypothesisVerificationRepository.existsByReleasePlanIdAndHypothesisName(
                RELEASE_PLAN_ID, HYPOTHESIS_NAME))
        .thenReturn(true);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(ReleasePlanPermissionDeniedException.class);
    verify(hypothesisVerificationRepository, never())
        .existsByReleasePlanIdAndHypothesisName(any(), any());
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("同じ計画に同じ仮説名の仮説検証があるとき、IllegalStateExceptionとなり保存もイベント発行もしない（INF-AD-06 同一性）")
  void shouldRejectWhenSameNameExists() {
    givenExisting();
    givenActorIsProductOwnerOrDeveloper(true);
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
  @DisplayName("同時の記録で保存時に一意制約に違反したとき、IllegalStateException（409）に変換し、DBのメッセージを含めず、イベントを発行しない")
  void shouldConvertUniqueViolationToConflict() {
    givenExisting();
    givenActorIsProductOwnerOrDeveloper(true);
    givenNameExists(false);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(VERIFICATION_ID);
    String dbMessage =
        "duplicate key value violates unique constraint uk_hypothesis_verifications_secret_detail";
    when(hypothesisVerificationRepository.saveAndFlush(any(HypothesisVerification.class)))
        .thenThrow(new DataIntegrityViolationException(dbMessage));

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(IllegalStateException.class)
        .satisfies(
            e ->
                assertThat(e.getMessage())
                    .doesNotContainIgnoringCase("duplicate key")
                    .doesNotContainIgnoringCase("uk_hypothesis_verifications_secret_detail")
                    .doesNotContainIgnoringCase("same name and target version"));
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("仮説（仮説内容）が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（代替フロー3a・制約1）")
  void shouldRejectBlankHypothesisContentWithoutSaving() {
    givenLenientRecordable();

    assertThatThrownBy(() -> service.execute(command(" ", EXPECTED_RESULT, null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("期待結果が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（代替フロー3a・制約1）")
  void shouldRejectBlankExpectedResultWithoutSaving() {
    givenLenientRecordable();

    assertThatThrownBy(() -> service.execute(command(HYPOTHESIS_CONTENT, " ", null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("仮説が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなり保存もイベント発行もしない（制約2）")
  void shouldRejectTooLongHypothesisContentWithoutSaving() {
    givenLenientRecordable();
    String over = "あ".repeat(HypothesisVerification.HYPOTHESIS_CONTENT_MAX_LENGTH + 1);

    assertThatThrownBy(() -> service.execute(command(over, EXPECTED_RESULT, null)))
        .isInstanceOf(IllegalArgumentException.class);
    assertNothingSavedOrPublished();
  }

  /** 入力の検査を権限・重複の確認の前後どちらで行っても、拒否されることだけを確かめるための用意。 */
  private void givenLenientRecordable() {
    lenient()
        .when(releasePlanRepository.findById(RELEASE_PLAN_ID))
        .thenReturn(Optional.of(existingPlan()));
    lenient()
        .when(releasePlanningRoleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(true);
    lenient()
        .when(
            hypothesisVerificationRepository.existsByReleasePlanIdAndHypothesisName(
                RELEASE_PLAN_ID, HYPOTHESIS_NAME))
        .thenReturn(false);
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(VERIFICATION_ID);
  }
}
