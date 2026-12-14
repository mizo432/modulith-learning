package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 利用状況（INF-AD-04）の単体テスト（UC-AD-009）。
 *
 * <p>初期状態は測定中（項目辞書が初期状態の正本）。許す遷移は測定中→完了だけで、完了は終端状態のため、完了からの遷移は
 * {@link IllegalStateException}（API では 409）で拒否する。拒否した場合はどの項目も変わらない。状態の判定は引数の検証より先に行う。
 * ES-07 から取得した値は切り詰め・補正せず、不正な値（負数、有限でない平均利用時間、最大文字数を超えるアクセス傾向）は
 * {@link IllegalArgumentException} で拒否する。最大文字数は Usage の定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("利用状況の単体テスト（UC-AD-009、INF-AD-04）")
class UsageTest {

  private static final SnowflakeId USAGE_ID = SnowflakeId.of(9301L);
  private static final String FEATURE_NAME = "リリースノート作成";
  private static final LocalDate PERIOD_START = LocalDate.of(2026, 11, 1);
  private static final LocalDate PERIOD_END = LocalDate.of(2026, 11, 30);

  private static final Integer USAGE_COUNT = 1234;
  private static final Integer ACTIVE_USER_COUNT = 56;
  private static final String ACCESS_TREND = "増加";
  private static final Double AVERAGE_USAGE_MINUTES = 12.5;

  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 14, 10, 0);
  private static final LocalDateTime COMPLETED_AT = LocalDateTime.of(2026, 12, 14, 10, 1);
  private static final LocalDateTime RETRIED_AT = LocalDateTime.of(2026, 12, 14, 11, 0);

  private static Usage start(String featureName, LocalDate periodStart, LocalDate periodEnd) {
    return Usage.startMeasuring(USAGE_ID, featureName, periodStart, periodEnd, CREATED_AT);
  }

  private static Usage measuring() {
    return start(FEATURE_NAME, PERIOD_START, PERIOD_END);
  }

  private static Usage completed() {
    Usage usage = measuring();
    usage.complete(
        USAGE_COUNT, ACTIVE_USER_COUNT, ACCESS_TREND, AVERAGE_USAGE_MINUTES, COMPLETED_AT);
    return usage;
  }

  /** 遷移の可否と結果に関わる項目の写し。拒否した操作で何も変わらないことを確かめる。 */
  private record Snapshot(
      UsageStatus status,
      String featureName,
      LocalDate periodStart,
      LocalDate periodEnd,
      @Nullable Integer usageCount,
      @Nullable Integer activeUserCount,
      @Nullable String accessTrend,
      @Nullable Double averageUsageMinutes,
      LocalDateTime createdAt,
      @Nullable LocalDateTime updatedAt) {

    static Snapshot of(Usage usage) {
      return new Snapshot(
          usage.getStatus(),
          usage.getFeatureName(),
          usage.getPeriodStart(),
          usage.getPeriodEnd(),
          usage.getUsageCount(),
          usage.getActiveUserCount(),
          usage.getAccessTrend(),
          usage.getAverageUsageMinutes(),
          usage.getCreatedAt(),
          usage.getUpdatedAt());
    }
  }

  private static void assertRejectedWithoutChange(
      Usage usage, Class<? extends RuntimeException> expected, Consumer<Usage> operation) {
    Snapshot before = Snapshot.of(usage);

    assertThatThrownBy(() -> operation.accept(usage)).isInstanceOf(expected);

    assertThat(Snapshot.of(usage)).isEqualTo(before);
  }

  @Nested
  @DisplayName("測定の開始（基本フロー4、初期状態）")
  class StartMeasuring {

    @Test
    @DisplayName("開始したとき、ID・機能名・測定期間を持ち、状態は測定中、任意項目と更新日時は未設定、作成日時は開始した時刻になる")
    void shouldStartInMeasuringStatus() {
      Usage usage = measuring();

      assertThat(usage.getId()).isEqualTo(USAGE_ID);
      assertThat(usage.getFeatureName()).isEqualTo(FEATURE_NAME);
      assertThat(usage.getPeriodStart()).isEqualTo(PERIOD_START);
      assertThat(usage.getPeriodEnd()).isEqualTo(PERIOD_END);
      assertThat(usage.getStatus()).isEqualTo(UsageStatus.MEASURING);
      assertThat(usage.getUsageCount()).isNull();
      assertThat(usage.getActiveUserCount()).isNull();
      assertThat(usage.getAccessTrend()).isNull();
      assertThat(usage.getAverageUsageMinutes()).isNull();
      assertThat(usage.getCreatedAt()).isEqualTo(CREATED_AT);
      assertThat(usage.getUpdatedAt()).isNull();
      assertThat(usage.getVersion()).isNull();
    }

    @Test
    @DisplayName("機能名が最大文字数ちょうどのとき、開始できる（ADR-002）")
    void shouldAcceptMaxLengthFeatureName() {
      String featureName = "あ".repeat(Usage.FEATURE_NAME_MAX_LENGTH);

      assertThat(start(featureName, PERIOD_START, PERIOD_END).getFeatureName())
          .isEqualTo(featureName);
    }

    @Test
    @DisplayName("測定期間の開始と終了が同じ日のとき、開始できる（1日だけの測定期間）")
    void shouldAcceptSingleDayPeriod() {
      Usage usage = start(FEATURE_NAME, PERIOD_START, PERIOD_START);

      assertThat(usage.getPeriodStart()).isEqualTo(PERIOD_START);
      assertThat(usage.getPeriodEnd()).isEqualTo(PERIOD_START);
    }

    @Test
    @DisplayName("機能名が空文字・空白だけのとき、IllegalArgumentExceptionで拒否する（INF-AD-04 機能名は必須）")
    void shouldRejectBlankFeatureName() {
      assertThatThrownBy(() -> start("", PERIOD_START, PERIOD_END))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> start("   ", PERIOD_START, PERIOD_END))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("機能名が最大文字数を1文字超えるとき、IllegalArgumentExceptionで拒否する")
    void shouldRejectTooLongFeatureName() {
      assertThatThrownBy(
              () -> start("あ".repeat(Usage.FEATURE_NAME_MAX_LENGTH + 1), PERIOD_START, PERIOD_END))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("測定期間の開始が終了より後のとき、IllegalArgumentExceptionで拒否する（測定期間として成り立たない）")
    void shouldRejectPeriodStartAfterEnd() {
      assertThatThrownBy(() -> start(FEATURE_NAME, PERIOD_END, PERIOD_START))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("必須の引数（ID・機能名・測定期間開始・測定期間終了・作成日時）がnullのとき、NullPointerExceptionで拒否する")
    void shouldRejectNullRequiredArguments() {
      assertThatThrownBy(
              () ->
                  Usage.startMeasuring(null, FEATURE_NAME, PERIOD_START, PERIOD_END, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () -> Usage.startMeasuring(USAGE_ID, null, PERIOD_START, PERIOD_END, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () -> Usage.startMeasuring(USAGE_ID, FEATURE_NAME, null, PERIOD_END, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () -> Usage.startMeasuring(USAGE_ID, FEATURE_NAME, PERIOD_START, null, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () -> Usage.startMeasuring(USAGE_ID, FEATURE_NAME, PERIOD_START, PERIOD_END, null))
          .isInstanceOf(NullPointerException.class);
    }
  }

  @Nested
  @DisplayName("測定の完了（ES-07 から取得した値の記録、測定中→完了）")
  class Complete {

    @Test
    @DisplayName("測定中で完了したとき、状態は完了になり、取得した値をそのまま持ち、更新日時を記録する（作成日時は変わらない）")
    void shouldCompleteWithFetchedValues() {
      Usage usage = completed();

      assertThat(usage.getStatus()).isEqualTo(UsageStatus.COMPLETED);
      assertThat(usage.getUsageCount()).isEqualTo(USAGE_COUNT);
      assertThat(usage.getActiveUserCount()).isEqualTo(ACTIVE_USER_COUNT);
      assertThat(usage.getAccessTrend()).isEqualTo(ACCESS_TREND);
      assertThat(usage.getAverageUsageMinutes()).isEqualTo(AVERAGE_USAGE_MINUTES);
      assertThat(usage.getUpdatedAt()).isEqualTo(COMPLETED_AT);
      assertThat(usage.getCreatedAt()).isEqualTo(CREATED_AT);
      assertThat(usage.getFeatureName()).isEqualTo(FEATURE_NAME);
      assertThat(usage.getPeriodStart()).isEqualTo(PERIOD_START);
      assertThat(usage.getPeriodEnd()).isEqualTo(PERIOD_END);
    }

    @Test
    @DisplayName("任意項目（利用頻度・アクティブユーザー数・アクセス傾向・平均利用時間）がすべてnullでも完了できる（INF-AD-04 任意）")
    void shouldCompleteWithoutOptionalValues() {
      Usage usage = measuring();

      usage.complete(null, null, null, null, COMPLETED_AT);

      assertThat(usage.getStatus()).isEqualTo(UsageStatus.COMPLETED);
      assertThat(usage.getUsageCount()).isNull();
      assertThat(usage.getActiveUserCount()).isNull();
      assertThat(usage.getAccessTrend()).isNull();
      assertThat(usage.getAverageUsageMinutes()).isNull();
    }

    @Test
    @DisplayName("アクセス傾向が空白だけのとき、未設定（null）として記録する")
    void shouldNormalizeBlankAccessTrend() {
      Usage usage = measuring();

      usage.complete(USAGE_COUNT, ACTIVE_USER_COUNT, "  ", AVERAGE_USAGE_MINUTES, COMPLETED_AT);

      assertThat(usage.getAccessTrend()).isNull();
    }

    @Test
    @DisplayName("利用頻度・アクティブユーザー数・平均利用時間が0のとき、0のまま記録する（0は未設定ではない）")
    void shouldKeepZeroValues() {
      Usage usage = measuring();

      usage.complete(0, 0, ACCESS_TREND, 0.0, COMPLETED_AT);

      assertThat(usage.getUsageCount()).isZero();
      assertThat(usage.getActiveUserCount()).isZero();
      assertThat(usage.getAverageUsageMinutes()).isZero();
    }

    @Test
    @DisplayName("アクセス傾向が最大文字数ちょうどのとき、そのまま記録する（ADR-002）")
    void shouldAcceptMaxLengthAccessTrend() {
      String accessTrend = "増".repeat(Usage.ACCESS_TREND_MAX_LENGTH);
      Usage usage = measuring();

      usage.complete(USAGE_COUNT, ACTIVE_USER_COUNT, accessTrend, AVERAGE_USAGE_MINUTES, COMPLETED_AT);

      assertThat(usage.getAccessTrend()).isEqualTo(accessTrend);
    }

    @Test
    @DisplayName("アクセス傾向が最大文字数を1文字超えるとき、切り詰めずにIllegalArgumentExceptionで拒否し、測定中のまま何も変わらない")
    void shouldRejectTooLongAccessTrend() {
      String accessTrend = "増".repeat(Usage.ACCESS_TREND_MAX_LENGTH + 1);

      assertRejectedWithoutChange(
          measuring(),
          IllegalArgumentException.class,
          usage ->
              usage.complete(
                  USAGE_COUNT, ACTIVE_USER_COUNT, accessTrend, AVERAGE_USAGE_MINUTES, COMPLETED_AT));
    }

    @Test
    @DisplayName("利用頻度・アクティブユーザー数が負数のとき、補正せずにIllegalArgumentExceptionで拒否し、何も変わらない")
    void shouldRejectNegativeCounts() {
      assertRejectedWithoutChange(
          measuring(),
          IllegalArgumentException.class,
          usage ->
              usage.complete(-1, ACTIVE_USER_COUNT, ACCESS_TREND, AVERAGE_USAGE_MINUTES, COMPLETED_AT));
      assertRejectedWithoutChange(
          measuring(),
          IllegalArgumentException.class,
          usage ->
              usage.complete(USAGE_COUNT, -1, ACCESS_TREND, AVERAGE_USAGE_MINUTES, COMPLETED_AT));
    }

    @Test
    @DisplayName("平均利用時間が負数・NaN・無限大のとき、IllegalArgumentExceptionで拒否し、何も変わらない")
    void shouldRejectInvalidAverageUsageMinutes() {
      for (Double invalid :
          new Double[] {-0.5, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
        assertRejectedWithoutChange(
            measuring(),
            IllegalArgumentException.class,
            usage ->
                usage.complete(USAGE_COUNT, ACTIVE_USER_COUNT, ACCESS_TREND, invalid, COMPLETED_AT));
      }
    }

    @Test
    @DisplayName("完了日時がnullのとき、NullPointerExceptionで拒否する")
    void shouldRejectNullNow() {
      assertThatThrownBy(
              () ->
                  measuring()
                      .complete(
                          USAGE_COUNT, ACTIVE_USER_COUNT, ACCESS_TREND, AVERAGE_USAGE_MINUTES, null))
          .isInstanceOf(NullPointerException.class);
    }
  }

  @Nested
  @DisplayName("終端状態（完了）は完全に不変（409）")
  class Terminal {

    @Test
    @DisplayName("完了した利用状況をもう一度完了しようとしたとき、IllegalStateExceptionで拒否し、どの項目も変わらない")
    void shouldRejectCompletingCompletedUsage() {
      assertRejectedWithoutChange(
          completed(),
          IllegalStateException.class,
          usage -> usage.complete(1, 2, "減少", 3.0, RETRIED_AT));
    }

    @Test
    @DisplayName("完了した利用状況に不正な値で完了しようとしたときも、引数の検証より先に状態で拒否する（IllegalStateException）")
    void shouldCheckStatusBeforeArguments() {
      assertRejectedWithoutChange(
          completed(),
          IllegalStateException.class,
          usage ->
              usage.complete(
                  -1, -1, "増".repeat(Usage.ACCESS_TREND_MAX_LENGTH + 1), Double.NaN, RETRIED_AT));
    }
  }
}
