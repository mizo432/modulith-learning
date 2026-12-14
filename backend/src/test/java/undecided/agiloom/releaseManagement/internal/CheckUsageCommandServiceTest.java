package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.invocation.Invocation;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import undecided.agiloom.releaseManagement.spi.Usage;
import undecided.agiloom.releaseManagement.spi.UsageChecked;
import undecided.agiloom.releaseManagement.spi.UsageStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 利用状況確認コマンドサービスの単体テスト（UC-AD-009）。
 *
 * <p>処理の順序は 入力の検証（400）→ 重複の判定（INF-AD-04 の単一性、409）→ ES-07 から取得（失敗は 502）→ 測定中で作成し完了へ
 * 遷移 → 保存 → EVT-AD-006（{@link UsageChecked}）の発行 とする（計画の実装アプローチ 5）。拒否した場合と ES-07 が失敗した場合は、
 * 保存もイベント発行もしないことを確かめる。同時の確認で一意制約に違反した場合は、リリース計画用の既存メッセージ（409）に頼らず、
 * 利用状況用のメッセージの {@link IllegalStateException} に変換する。保存の方法（save / saveAndFlush）は実装に任せ、保存がちょうど
 * 1 回であることを確かめる。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("利用状況確認コマンドサービスの単体テスト（UC-AD-009）")
class CheckUsageCommandServiceTest {

  private static final SnowflakeId USAGE_ID = SnowflakeId.of(9301L);
  private static final String FEATURE_NAME = "リリースノート作成";
  private static final LocalDate PERIOD_START = LocalDate.of(2026, 11, 1);
  private static final LocalDate PERIOD_END = LocalDate.of(2026, 11, 30);

  private static final UsageAnalyticsResult FETCHED =
      new UsageAnalyticsResult(1234, 56, "増加", 12.5);

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 10, 0);

  private static final Set<String> SAVE_METHODS = Set.of("save", "saveAndFlush");

  @Mock private UsageRepository usageRepository;
  @Mock private UsageAnalyticsClient usageAnalyticsClient;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private CheckUsageCommandService service;

  @BeforeEach
  void setUp() {
    Clock clock = Clock.fixed(NOW.atZone(ZONE).toInstant(), ZONE);
    service =
        new CheckUsageCommandService(
            usageRepository, usageAnalyticsClient, snowflakeIdGenerator, eventPublisher, clock);
  }

  private static CheckUsageCommand command() {
    return new CheckUsageCommand(FEATURE_NAME, PERIOD_START, PERIOD_END);
  }

  private void givenNotRegisteredYet() {
    when(usageRepository.existsByFeatureNameAndPeriodStartAndPeriodEnd(
            FEATURE_NAME, PERIOD_START, PERIOD_END))
        .thenReturn(false);
  }

  private void givenSaveReturnsArgument() {
    lenient().when(usageRepository.save(any())).thenAnswer(i -> i.getArgument(0));
    lenient().when(usageRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
  }

  private void givenCheckable(UsageAnalyticsResult fetched) {
    givenNotRegisteredYet();
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(USAGE_ID);
    when(usageAnalyticsClient.fetchUsage(FEATURE_NAME, PERIOD_START, PERIOD_END))
        .thenReturn(fetched);
    givenSaveReturnsArgument();
  }

  private List<Invocation> saveInvocations() {
    return mockingDetails(usageRepository).getInvocations().stream()
        .filter(invocation -> SAVE_METHODS.contains(invocation.getMethod().getName()))
        .toList();
  }

  /** ちょうど 1 回保存した利用状況を返す。 */
  private Usage savedUsage() {
    List<Invocation> saves = saveInvocations();
    assertThat(saves).as("利用状況の保存はちょうど 1 回").hasSize(1);
    return saves.get(0).getArgument(0);
  }

  private UsageChecked publishedEvent() {
    ArgumentCaptor<UsageChecked> captor = ArgumentCaptor.forClass(UsageChecked.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    assertThat(saveInvocations()).isEmpty();
    verifyNoInteractions(eventPublisher);
  }

  // ---- 正常系（基本フロー3〜4、後置条件） ----

  @Test
  @DisplayName("確認したとき、ES-07に機能名・測定期間開始・測定期間終了で利用状況を問い合わせる（基本フロー3）")
  void shouldFetchUsageFromAnalytics() {
    givenCheckable(FETCHED);

    service.check(command());

    verify(usageAnalyticsClient).fetchUsage(FEATURE_NAME, PERIOD_START, PERIOD_END);
  }

  @Test
  @DisplayName("ES-07から取得したとき、Snowflake IDで採番し、取得した値を持つ完了の利用状況を1件保存してIDを返す（基本フロー4）")
  void shouldSaveCompletedUsageWithFetchedValues() {
    givenCheckable(FETCHED);

    SnowflakeId id = service.check(command());

    assertThat(id).isEqualTo(USAGE_ID);
    Usage saved = savedUsage();
    assertThat(saved.getId()).isEqualTo(USAGE_ID);
    assertThat(saved.getFeatureName()).isEqualTo(FEATURE_NAME);
    assertThat(saved.getPeriodStart()).isEqualTo(PERIOD_START);
    assertThat(saved.getPeriodEnd()).isEqualTo(PERIOD_END);
    assertThat(saved.getUsageCount()).isEqualTo(1234);
    assertThat(saved.getActiveUserCount()).isEqualTo(56);
    assertThat(saved.getAccessTrend()).isEqualTo("増加");
    assertThat(saved.getAverageUsageMinutes()).isEqualTo(12.5);
    assertThat(saved.getStatus()).isEqualTo(UsageStatus.COMPLETED);
    assertThat(saved.getCreatedAt()).isEqualTo(NOW);
    assertThat(saved.getUpdatedAt()).isEqualTo(NOW);
  }

  @Test
  @DisplayName("ES-07が任意項目を返さなかったとき、未設定（null）のまま完了の利用状況を保存する（INF-AD-04 任意）")
  void shouldSaveUsageWithoutOptionalValues() {
    givenCheckable(new UsageAnalyticsResult(null, null, null, null));

    service.check(command());

    Usage saved = savedUsage();
    assertThat(saved.getStatus()).isEqualTo(UsageStatus.COMPLETED);
    assertThat(saved.getUsageCount()).isNull();
    assertThat(saved.getActiveUserCount()).isNull();
    assertThat(saved.getAccessTrend()).isNull();
    assertThat(saved.getAverageUsageMinutes()).isNull();
  }

  @Test
  @DisplayName("保存した後に、UsageChecked（EVT-AD-006）を1回だけ発行し、保存した値（ID・機能名・測定期間・利用頻度・アクティブユーザー数・アクセス傾向）を持つ（後置条件）")
  void shouldPublishUsageCheckedAfterSave() {
    givenCheckable(FETCHED);

    service.check(command());

    Usage saved = savedUsage();
    UsageChecked event = publishedEvent();
    // Mockito の呼び出し番号はモックをまたいで通しで振られるため、保存と発行の前後を番号で比べる
    assertThat(saveInvocations().get(0).getSequenceNumber())
        .as("保存はイベント発行より前")
        .isLessThan(
            mockingDetails(eventPublisher).getInvocations().iterator().next().getSequenceNumber());
    assertThat(event.usageId()).isEqualTo(saved.getId());
    assertThat(event.featureName()).isEqualTo(FEATURE_NAME);
    assertThat(event.periodStart()).isEqualTo(PERIOD_START);
    assertThat(event.periodEnd()).isEqualTo(PERIOD_END);
    assertThat(event.usageCount()).isEqualTo(1234);
    assertThat(event.activeUserCount()).isEqualTo(56);
    assertThat(event.accessTrend()).isEqualTo("増加");
  }

  // ---- 重複（INF-AD-04 の単一性・同一性） ----

  @Test
  @DisplayName("同じ機能名・測定期間の利用状況がすでにあるとき、IllegalStateException（409）で拒否し、ES-07に問い合わせず、保存も発行もしない")
  void shouldRejectDuplicateBeforeFetching() {
    // 採番を重複の判定の前後どちらで行うかは実装に任せる
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(USAGE_ID);
    when(usageRepository.existsByFeatureNameAndPeriodStartAndPeriodEnd(
            FEATURE_NAME, PERIOD_START, PERIOD_END))
        .thenReturn(true);

    assertThatThrownBy(() -> service.check(command()))
        .isInstanceOf(IllegalStateException.class);

    verifyNoInteractions(usageAnalyticsClient);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("同時の確認で一意制約に違反したとき、利用状況用のメッセージのIllegalStateException（409）に変換し、イベントを発行しない")
  void shouldConvertUniqueViolationToConflict() {
    givenNotRegisteredYet();
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(USAGE_ID);
    when(usageAnalyticsClient.fetchUsage(FEATURE_NAME, PERIOD_START, PERIOD_END))
        .thenReturn(FETCHED);
    DataIntegrityViolationException violation =
        new DataIntegrityViolationException("duplicate key value violates unique constraint");
    lenient().when(usageRepository.save(any())).thenThrow(violation);
    lenient().when(usageRepository.saveAndFlush(any())).thenThrow(violation);

    assertThatThrownBy(() -> service.check(command()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessage("Usage already exists for the same feature and measurement period");

    verifyNoInteractions(eventPublisher);
  }

  // ---- ES-07 の失敗（代替フロー3a） ----

  @Test
  @DisplayName("ES-07への接続や応答に失敗したとき、UsageAnalyticsExceptionをそのまま伝え、保存も発行もしない（代替フロー3a）")
  void shouldNotSaveWhenAnalyticsFails() {
    givenNotRegisteredYet();
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(USAGE_ID);
    UsageAnalyticsException failure = new UsageAnalyticsException("ES-07 API connection failed");
    when(usageAnalyticsClient.fetchUsage(FEATURE_NAME, PERIOD_START, PERIOD_END))
        .thenThrow(failure);

    assertThatThrownBy(() -> service.check(command())).isSameAs(failure);

    assertNothingSavedOrPublished();
  }

  /** ES-07 が返しうる、利用状況として記録できない値（ES-07 制約「取得されたデータは正確に記録する」）。 */
  static Stream<Arguments> invalidFetchedValues() {
    return Stream.of(
        Arguments.of("負の利用頻度", new UsageAnalyticsResult(-1, 56, "増加", 12.5)),
        Arguments.of("負のアクティブユーザー数", new UsageAnalyticsResult(1234, -1, "増加", 12.5)),
        Arguments.of("負の平均利用時間", new UsageAnalyticsResult(1234, 56, "増加", -0.5)),
        Arguments.of("NaN の平均利用時間", new UsageAnalyticsResult(1234, 56, "増加", Double.NaN)),
        Arguments.of(
            "無限大の平均利用時間",
            new UsageAnalyticsResult(1234, 56, "増加", Double.POSITIVE_INFINITY)),
        Arguments.of(
            "最大文字数を超えるアクセス傾向",
            new UsageAnalyticsResult(
                1234, 56, "増".repeat(Usage.ACCESS_TREND_MAX_LENGTH + 1), 12.5)));
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("invalidFetchedValues")
  @DisplayName("ES-07の応答値が利用状況として不正なとき、切り詰め・補正せずUsageAnalyticsException（502）とし、保存も発行もしない（代替フロー3a）")
  void shouldTreatInvalidFetchedValuesAsAnalyticsFailure(
      String description, UsageAnalyticsResult fetched) {
    givenCheckable(fetched);

    assertThatThrownBy(() -> service.check(command()))
        .isInstanceOf(UsageAnalyticsException.class)
        .hasCauseInstanceOf(IllegalArgumentException.class);

    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("ES-07の応答値が上限ちょうど・0のとき、そのまま完了の利用状況として保存する（不正値の判定の境界）")
  void shouldSaveBoundaryFetchedValues() {
    String accessTrend = "増".repeat(Usage.ACCESS_TREND_MAX_LENGTH);
    givenCheckable(new UsageAnalyticsResult(0, 0, accessTrend, 0.0));

    service.check(command());

    Usage saved = savedUsage();
    assertThat(saved.getUsageCount()).isZero();
    assertThat(saved.getActiveUserCount()).isZero();
    assertThat(saved.getAverageUsageMinutes()).isZero();
    assertThat(saved.getAccessTrend()).isEqualTo(accessTrend);
  }

  @Test
  @DisplayName("ES-07のアクセス傾向が空白だけのとき（最大文字数を超える長さでも）、未設定（null）として登録する")
  void shouldSaveBlankAccessTrendAsNull() {
    givenCheckable(
        new UsageAnalyticsResult(1234, 56, " ".repeat(Usage.ACCESS_TREND_MAX_LENGTH + 1), 12.5));

    service.check(command());

    assertThat(savedUsage().getAccessTrend()).isNull();
    assertThat(publishedEvent().accessTrend()).isNull();
  }

  // ---- 入力の検証（ES-07 に問い合わせる前に拒否する） ----

  @Test
  @DisplayName("測定期間の開始が終了より後のとき、IllegalArgumentException（400）で拒否し、ES-07に問い合わせず、保存も発行もしない")
  void shouldRejectInvalidPeriodBeforeFetching() {
    lenient()
        .when(usageRepository.existsByFeatureNameAndPeriodStartAndPeriodEnd(any(), any(), any()))
        .thenReturn(false);
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(USAGE_ID);

    assertThatThrownBy(
            () -> service.check(new CheckUsageCommand(FEATURE_NAME, PERIOD_END, PERIOD_START)))
        .isInstanceOf(IllegalArgumentException.class);

    verifyNoInteractions(usageAnalyticsClient);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("機能名が空白だけ・最大文字数を超えるとき、IllegalArgumentException（400）で拒否し、ES-07に問い合わせない")
  void shouldRejectInvalidFeatureNameBeforeFetching() {
    lenient()
        .when(usageRepository.existsByFeatureNameAndPeriodStartAndPeriodEnd(any(), any(), any()))
        .thenReturn(false);
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(USAGE_ID);

    assertThatThrownBy(
            () -> service.check(new CheckUsageCommand("   ", PERIOD_START, PERIOD_END)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () ->
                service.check(
                    new CheckUsageCommand(
                        "あ".repeat(Usage.FEATURE_NAME_MAX_LENGTH + 1), PERIOD_START, PERIOD_END)))
        .isInstanceOf(IllegalArgumentException.class);

    verifyNoInteractions(usageAnalyticsClient);
    assertNothingSavedOrPublished();
  }
}
