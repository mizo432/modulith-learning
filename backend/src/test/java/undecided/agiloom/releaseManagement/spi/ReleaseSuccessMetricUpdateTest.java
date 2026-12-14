package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標（INF-AD-05）の更新の単体テスト（UC-AD-011）。
 *
 * <p>更新できるのは目標値・測定方法・測定頻度だけ（基本フロー4）。指標名・単位・状態・作成者・作成日時・計画 ID は変えない
 * （docs/plans/issue-784-plan.md U1・U4）。終端状態（達成）は完全に不変（409 の元になる IllegalStateException）。検証の規則は定義
 * （UC-AD-010）と同じで、最大文字数・桁数は ReleaseSuccessMetric の定数を基準に組み立て、数値を直書きしない（ADR-002）。拒否した場合に
 * 一部の項目だけが書き換わる誤りを検出するため、拒否の後に元の値が残ることを確かめる。
 */
@Tag("small")
@DisplayName("成功指標（INF-AD-05）の更新の単体テスト（UC-AD-011）")
class ReleaseSuccessMetricUpdateTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId METRIC_ID = SnowflakeId.of(9301L);
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);

  private static final String NAME = "週次アクティブユーザー数";
  private static final String UNIT = "人";
  private static final long OLD_TARGET_VALUE = 1200L;
  private static final String OLD_MEASUREMENT_METHOD = "アクセスログから週ごとの一意なユーザー数を数える";
  private static final String OLD_MEASUREMENT_FREQUENCY = "WEEKLY";
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 14, 10, 30);

  private static final long NEW_TARGET_VALUE = 1500L;
  private static final String NEW_MEASUREMENT_METHOD = "製品分析ツールの週次レポートの値を使う";
  private static final String NEW_MEASUREMENT_FREQUENCY = "EVERY_SPRINT";
  private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 15, 11, 30);

  private static ReleaseSuccessMetric definedMetric() {
    return ReleaseSuccessMetric.define(
        METRIC_ID,
        RELEASE_PLAN_ID,
        NAME,
        OLD_TARGET_VALUE,
        OLD_MEASUREMENT_METHOD,
        OLD_MEASUREMENT_FREQUENCY,
        UNIT,
        CREATED_BY,
        CREATED_AT);
  }

  /** 指定した状態の成功指標。状態の遷移は UC-AD-011 の範囲外のため、同じパッケージから状態を直接設定する。 */
  private static ReleaseSuccessMetric metricIn(ReleaseSuccessMetricStatus status) {
    ReleaseSuccessMetric metric = definedMetric();
    metric.status = status;
    return metric;
  }

  private static void assertUnchanged(ReleaseSuccessMetric metric) {
    assertThat(metric.getTargetValue()).isEqualTo(OLD_TARGET_VALUE);
    assertThat(metric.getMeasurementMethod()).isEqualTo(OLD_MEASUREMENT_METHOD);
    assertThat(metric.getMeasurementFrequency()).isEqualTo(OLD_MEASUREMENT_FREQUENCY);
    assertThat(metric.getUpdatedAt()).isEqualTo(CREATED_AT);
  }

  @Nested
  @DisplayName("更新する（基本フロー4〜6）")
  class Update {

    @Test
    @DisplayName("目標値・測定方法・測定頻度を新しい値にし、更新日時を記録する")
    void shouldReplaceEditableFields() {
      ReleaseSuccessMetric metric = definedMetric();

      metric.update(NEW_TARGET_VALUE, NEW_MEASUREMENT_METHOD, NEW_MEASUREMENT_FREQUENCY, UPDATED_AT);

      assertThat(metric.getTargetValue()).isEqualTo(NEW_TARGET_VALUE);
      assertThat(metric.getMeasurementMethod()).isEqualTo(NEW_MEASUREMENT_METHOD);
      assertThat(metric.getMeasurementFrequency()).isEqualTo(NEW_MEASUREMENT_FREQUENCY);
      assertThat(metric.getUpdatedAt()).isEqualTo(UPDATED_AT);
    }

    @Test
    @DisplayName("更新しても、ID・計画ID・指標名・単位・状態・作成者・作成日時は変わらない（U1・U4）")
    void shouldKeepNonEditableFields() {
      ReleaseSuccessMetric metric = definedMetric();

      metric.update(NEW_TARGET_VALUE, NEW_MEASUREMENT_METHOD, NEW_MEASUREMENT_FREQUENCY, UPDATED_AT);

      assertThat(metric.getId()).isEqualTo(METRIC_ID);
      assertThat(metric.getReleasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(metric.getName()).isEqualTo(NAME);
      assertThat(metric.getUnit()).isEqualTo(UNIT);
      assertThat(metric.getStatus()).isEqualTo(ReleaseSuccessMetricStatus.DEFINED);
      assertThat(metric.getCreatedBy()).isEqualTo(CREATED_BY);
      assertThat(metric.getCreatedAt()).isEqualTo(CREATED_AT);
    }

    @ParameterizedTest
    @EnumSource(
        value = ReleaseSuccessMetricStatus.class,
        names = {"DEFINED", "MEASURING", "NOT_ACHIEVED"})
    @DisplayName("定義済・測定中・未達成（終端状態でない）の指標は更新でき、状態は変わらない（U1・U2）")
    void shouldUpdateNonTerminalStatusWithoutChangingIt(ReleaseSuccessMetricStatus status) {
      ReleaseSuccessMetric metric = metricIn(status);

      metric.update(NEW_TARGET_VALUE, NEW_MEASUREMENT_METHOD, NEW_MEASUREMENT_FREQUENCY, UPDATED_AT);

      assertThat(metric.getTargetValue()).isEqualTo(NEW_TARGET_VALUE);
      assertThat(metric.getStatus()).isEqualTo(status);
    }

    @Test
    @DisplayName("目標値が1（正の整数の最小値）のとき、更新できる（UC 制約2）")
    void shouldAcceptTargetValueOne() {
      ReleaseSuccessMetric metric = definedMetric();

      metric.update(1L, NEW_MEASUREMENT_METHOD, NEW_MEASUREMENT_FREQUENCY, UPDATED_AT);

      assertThat(metric.getTargetValue()).isEqualTo(1L);
    }

    @Test
    @DisplayName("測定方法・測定頻度が最大文字数ちょうどのとき、更新できる（ADR-002）")
    void shouldAcceptMaxLength() {
      ReleaseSuccessMetric metric = definedMetric();
      String method = "い".repeat(ReleaseSuccessMetric.MEASUREMENT_METHOD_MAX_LENGTH);
      String frequency = "A".repeat(ReleaseSuccessMetric.MEASUREMENT_FREQUENCY_MAX_LENGTH);

      metric.update(NEW_TARGET_VALUE, method, frequency, UPDATED_AT);

      assertThat(metric.getMeasurementMethod()).isEqualTo(method);
      assertThat(metric.getMeasurementFrequency()).isEqualTo(frequency);
    }
  }

  @Nested
  @DisplayName("終端状態（達成）は完全に不変（U2）")
  class Terminal {

    @Test
    @DisplayName("達成の指標を更新したとき、IllegalStateExceptionとなり、値・更新日時・状態は変わらない")
    void shouldRejectAchieved() {
      ReleaseSuccessMetric metric = metricIn(ReleaseSuccessMetricStatus.ACHIEVED);

      assertThatThrownBy(
              () ->
                  metric.update(
                      NEW_TARGET_VALUE, NEW_MEASUREMENT_METHOD, NEW_MEASUREMENT_FREQUENCY, UPDATED_AT))
          .isInstanceOf(IllegalStateException.class);
      assertUnchanged(metric);
      assertThat(metric.getStatus()).isEqualTo(ReleaseSuccessMetricStatus.ACHIEVED);
    }

    @Test
    @DisplayName("達成の指標を不正な値で更新したときも、入力の検証より先に終端状態として拒否する（IllegalStateException）")
    void shouldRejectAchievedBeforeValidation() {
      ReleaseSuccessMetric metric = metricIn(ReleaseSuccessMetricStatus.ACHIEVED);

      assertThatThrownBy(
              () -> metric.update(0L, " ", NEW_MEASUREMENT_FREQUENCY, UPDATED_AT))
          .isInstanceOf(IllegalStateException.class);
      assertUnchanged(metric);
    }
  }

  @Nested
  @DisplayName("入力の検証（代替フロー4a、UC 制約1・制約2、BUC-AD-05 制約1、ADR-002、ADR-004）。拒否したときは何も変えない")
  class Validation {

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L})
    @DisplayName("目標値が1未満のとき、IllegalArgumentExceptionとなる（UC 制約2）")
    void shouldRejectNonPositiveTargetValue(long targetValue) {
      ReleaseSuccessMetric metric = definedMetric();

      assertThatThrownBy(
              () ->
                  metric.update(
                      targetValue, NEW_MEASUREMENT_METHOD, NEW_MEASUREMENT_FREQUENCY, UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertUnchanged(metric);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " \t"})
    @DisplayName("測定方法が空・空白だけのとき、IllegalArgumentExceptionとなる（UC 制約1）")
    void shouldRejectBlankMeasurementMethod(String method) {
      ReleaseSuccessMetric metric = definedMetric();

      assertThatThrownBy(
              () -> metric.update(NEW_TARGET_VALUE, method, NEW_MEASUREMENT_FREQUENCY, UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertUnchanged(metric);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    @DisplayName("測定頻度が空・空白だけのとき、IllegalArgumentExceptionとなり、先に正しい目標値・測定方法も書き換えない（BUC-AD-05 制約1）")
    void shouldRejectBlankMeasurementFrequency(String frequency) {
      ReleaseSuccessMetric metric = definedMetric();

      assertThatThrownBy(
              () -> metric.update(NEW_TARGET_VALUE, NEW_MEASUREMENT_METHOD, frequency, UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertUnchanged(metric);
    }

    @Test
    @DisplayName("測定方法が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる")
    void shouldRejectTooLongMeasurementMethod() {
      ReleaseSuccessMetric metric = definedMetric();
      String method = "い".repeat(ReleaseSuccessMetric.MEASUREMENT_METHOD_MAX_LENGTH + 1);

      assertThatThrownBy(
              () -> metric.update(NEW_TARGET_VALUE, method, NEW_MEASUREMENT_FREQUENCY, UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertUnchanged(metric);
    }

    @Test
    @DisplayName("測定頻度が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる")
    void shouldRejectTooLongMeasurementFrequency() {
      ReleaseSuccessMetric metric = definedMetric();
      String frequency = "A".repeat(ReleaseSuccessMetric.MEASUREMENT_FREQUENCY_MAX_LENGTH + 1);

      assertThatThrownBy(
              () -> metric.update(NEW_TARGET_VALUE, NEW_MEASUREMENT_METHOD, frequency, UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertUnchanged(metric);
    }

    @ParameterizedTest
    @ValueSource(strings = {"weekly", "WEEK-LY", "週次"})
    @DisplayName("測定頻度が英大文字とアンダースコア以外（小文字・記号・日本語ラベル）を含むとき、IllegalArgumentExceptionとなる（ADR-004）")
    void shouldRejectNonCodeMeasurementFrequency(String frequency) {
      ReleaseSuccessMetric metric = definedMetric();

      assertThatThrownBy(
              () -> metric.update(NEW_TARGET_VALUE, NEW_MEASUREMENT_METHOD, frequency, UPDATED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertUnchanged(metric);
    }

    @Test
    @DisplayName("測定方法・測定頻度・更新日時がnullのとき、NullPointerExceptionとなり何も変えない")
    void shouldRejectNulls() {
      ReleaseSuccessMetric metric = definedMetric();

      assertThatThrownBy(
              () -> metric.update(NEW_TARGET_VALUE, null, NEW_MEASUREMENT_FREQUENCY, UPDATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () -> metric.update(NEW_TARGET_VALUE, NEW_MEASUREMENT_METHOD, null, UPDATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  metric.update(
                      NEW_TARGET_VALUE, NEW_MEASUREMENT_METHOD, NEW_MEASUREMENT_FREQUENCY, null))
          .isInstanceOf(NullPointerException.class);
      assertUnchanged(metric);
    }
  }
}
