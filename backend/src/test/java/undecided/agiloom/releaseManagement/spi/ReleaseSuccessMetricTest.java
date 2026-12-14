package undecided.agiloom.releaseManagement.spi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標（INF-AD-05）の単体テスト（UC-AD-010）。
 *
 * <p>初期状態は定義済（項目辞書が初期状態の正本）。目標値・測定方法は必須（UC 制約1）、測定頻度も必須（BUC-AD-05 制約1）、指標名・
 * 単位は項目辞書で必須（docs/plans/issue-783-plan.md R2・R3）。目標値は正の整数（UC 制約2）。測定頻度はカテゴリーのコード値
 * （英大文字とアンダースコア、ADR-004、R5）。最大文字数は ReleaseSuccessMetric の定数を基準に組み立て、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("成功指標の単体テスト（UC-AD-010、INF-AD-05）")
class ReleaseSuccessMetricTest {

  // ID 同士の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId METRIC_ID = SnowflakeId.of(9301L);
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId CREATED_BY = SnowflakeId.of(8001L);

  private static final String NAME = "週次アクティブユーザー数";
  private static final long TARGET_VALUE = 1200L;
  private static final String MEASUREMENT_METHOD = "アクセスログから週ごとの一意なユーザー数を数える";
  private static final String MEASUREMENT_FREQUENCY = "WEEKLY";
  private static final String UNIT = "人";
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 14, 10, 30);

  private static ReleaseSuccessMetric define(
      String name, long targetValue, String measurementMethod, String measurementFrequency, String unit) {
    return ReleaseSuccessMetric.define(
        METRIC_ID,
        RELEASE_PLAN_ID,
        name,
        targetValue,
        measurementMethod,
        measurementFrequency,
        unit,
        CREATED_BY,
        CREATED_AT);
  }

  private static ReleaseSuccessMetric defineValid() {
    return define(NAME, TARGET_VALUE, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY, UNIT);
  }

  @Nested
  @DisplayName("定義できる場合（基本フロー4・5）")
  class Define {

    @Test
    @DisplayName("定義したとき、入力内容・計画ID・作成者・作成日時を持ち、状態は定義済、更新日時は作成日時と同じになる")
    void shouldDefineWithInitialStatus() {
      ReleaseSuccessMetric metric = defineValid();

      assertThat(metric.getId()).isEqualTo(METRIC_ID);
      assertThat(metric.getReleasePlanId()).isEqualTo(RELEASE_PLAN_ID);
      assertThat(metric.getName()).isEqualTo(NAME);
      assertThat(metric.getTargetValue()).isEqualTo(TARGET_VALUE);
      assertThat(metric.getMeasurementMethod()).isEqualTo(MEASUREMENT_METHOD);
      assertThat(metric.getMeasurementFrequency()).isEqualTo(MEASUREMENT_FREQUENCY);
      assertThat(metric.getUnit()).isEqualTo(UNIT);
      assertThat(metric.getStatus()).isEqualTo(ReleaseSuccessMetricStatus.DEFINED);
      assertThat(metric.getCreatedBy()).isEqualTo(CREATED_BY);
      assertThat(metric.getCreatedAt()).isEqualTo(CREATED_AT);
      assertThat(metric.getUpdatedAt()).isEqualTo(CREATED_AT);
      assertThat(metric.getVersion()).isNull();
    }

    @Test
    @DisplayName("目標値が1（正の整数の最小値）のとき、定義できる（UC 制約2）")
    void shouldAcceptTargetValueOne() {
      assertThat(define(NAME, 1L, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY, UNIT).getTargetValue())
          .isEqualTo(1L);
    }

    @Test
    @DisplayName("指標名・測定方法・単位・測定頻度が最大文字数ちょうどのとき、定義できる（ADR-002）")
    void shouldAcceptMaxLength() {
      String name = "あ".repeat(ReleaseSuccessMetric.NAME_MAX_LENGTH);
      String method = "い".repeat(ReleaseSuccessMetric.MEASUREMENT_METHOD_MAX_LENGTH);
      String unit = "う".repeat(ReleaseSuccessMetric.UNIT_MAX_LENGTH);
      String frequency = "A".repeat(ReleaseSuccessMetric.MEASUREMENT_FREQUENCY_MAX_LENGTH);

      ReleaseSuccessMetric metric = define(name, TARGET_VALUE, method, frequency, unit);

      assertThat(metric.getName()).isEqualTo(name);
      assertThat(metric.getMeasurementMethod()).isEqualTo(method);
      assertThat(metric.getUnit()).isEqualTo(unit);
      assertThat(metric.getMeasurementFrequency()).isEqualTo(frequency);
    }

    @Test
    @DisplayName("測定頻度はアンダースコアを含む英大文字のコード値を受け付ける（ADR-004 カテゴリーのコード値）")
    void shouldAcceptFrequencyCodeWithUnderscore() {
      assertThat(
              define(NAME, TARGET_VALUE, MEASUREMENT_METHOD, "EVERY_SPRINT", UNIT)
                  .getMeasurementFrequency())
          .isEqualTo("EVERY_SPRINT");
    }
  }

  @Nested
  @DisplayName("必須項目（UC 代替フロー3a・制約1、BUC-AD-05 制約1、INF-AD-05 必須）")
  class Required {

    @Test
    @DisplayName("指標名が空・空白だけのとき、IllegalArgumentExceptionとなる")
    void shouldRejectBlankName() {
      assertThatThrownBy(() -> define("", TARGET_VALUE, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY, UNIT))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(
              () -> define("  ", TARGET_VALUE, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY, UNIT))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("測定方法が空・空白だけのとき、IllegalArgumentExceptionとなる（UC 制約1）")
    void shouldRejectBlankMeasurementMethod() {
      assertThatThrownBy(() -> define(NAME, TARGET_VALUE, "", MEASUREMENT_FREQUENCY, UNIT))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> define(NAME, TARGET_VALUE, " \t", MEASUREMENT_FREQUENCY, UNIT))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("測定頻度が空・空白だけのとき、IllegalArgumentExceptionとなる（BUC-AD-05 制約1）")
    void shouldRejectBlankMeasurementFrequency() {
      assertThatThrownBy(() -> define(NAME, TARGET_VALUE, MEASUREMENT_METHOD, "", UNIT))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> define(NAME, TARGET_VALUE, MEASUREMENT_METHOD, "  ", UNIT))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("単位が空・空白だけのとき、IllegalArgumentExceptionとなる")
    void shouldRejectBlankUnit() {
      assertThatThrownBy(
              () -> define(NAME, TARGET_VALUE, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY, ""))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(
              () -> define(NAME, TARGET_VALUE, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY, " "))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("ID・計画ID・文字列項目・作成者・作成日時がnullのとき、NullPointerExceptionとなる")
    void shouldRejectNulls() {
      assertThatThrownBy(
              () ->
                  ReleaseSuccessMetric.define(
                      null, RELEASE_PLAN_ID, NAME, TARGET_VALUE, MEASUREMENT_METHOD,
                      MEASUREMENT_FREQUENCY, UNIT, CREATED_BY, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  ReleaseSuccessMetric.define(
                      METRIC_ID, null, NAME, TARGET_VALUE, MEASUREMENT_METHOD,
                      MEASUREMENT_FREQUENCY, UNIT, CREATED_BY, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  ReleaseSuccessMetric.define(
                      METRIC_ID, RELEASE_PLAN_ID, null, TARGET_VALUE, MEASUREMENT_METHOD,
                      MEASUREMENT_FREQUENCY, UNIT, CREATED_BY, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  ReleaseSuccessMetric.define(
                      METRIC_ID, RELEASE_PLAN_ID, NAME, TARGET_VALUE, null,
                      MEASUREMENT_FREQUENCY, UNIT, CREATED_BY, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  ReleaseSuccessMetric.define(
                      METRIC_ID, RELEASE_PLAN_ID, NAME, TARGET_VALUE, MEASUREMENT_METHOD, null,
                      UNIT, CREATED_BY, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  ReleaseSuccessMetric.define(
                      METRIC_ID, RELEASE_PLAN_ID, NAME, TARGET_VALUE, MEASUREMENT_METHOD,
                      MEASUREMENT_FREQUENCY, null, CREATED_BY, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  ReleaseSuccessMetric.define(
                      METRIC_ID, RELEASE_PLAN_ID, NAME, TARGET_VALUE, MEASUREMENT_METHOD,
                      MEASUREMENT_FREQUENCY, UNIT, null, CREATED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(
              () ->
                  ReleaseSuccessMetric.define(
                      METRIC_ID, RELEASE_PLAN_ID, NAME, TARGET_VALUE, MEASUREMENT_METHOD,
                      MEASUREMENT_FREQUENCY, UNIT, CREATED_BY, null))
          .isInstanceOf(NullPointerException.class);
    }
  }

  @Nested
  @DisplayName("目標値は正の整数（UC 制約2）")
  class TargetValue {

    @Test
    @DisplayName("目標値が0のとき、IllegalArgumentExceptionとなる")
    void shouldRejectZero() {
      assertThatThrownBy(
              () -> define(NAME, 0L, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY, UNIT))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("目標値が負数のとき、IllegalArgumentExceptionとなる")
    void shouldRejectNegative() {
      assertThatThrownBy(
              () -> define(NAME, -1L, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY, UNIT))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Nested
  @DisplayName("最大文字数・形式（ADR-002、ADR-004）")
  class Limits {

    @Test
    @DisplayName("指標名が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる")
    void shouldRejectTooLongName() {
      String name = "あ".repeat(ReleaseSuccessMetric.NAME_MAX_LENGTH + 1);

      assertThatThrownBy(
              () -> define(name, TARGET_VALUE, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY, UNIT))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("測定方法が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる")
    void shouldRejectTooLongMeasurementMethod() {
      String method = "い".repeat(ReleaseSuccessMetric.MEASUREMENT_METHOD_MAX_LENGTH + 1);

      assertThatThrownBy(() -> define(NAME, TARGET_VALUE, method, MEASUREMENT_FREQUENCY, UNIT))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("単位が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる")
    void shouldRejectTooLongUnit() {
      String unit = "う".repeat(ReleaseSuccessMetric.UNIT_MAX_LENGTH + 1);

      assertThatThrownBy(
              () -> define(NAME, TARGET_VALUE, MEASUREMENT_METHOD, MEASUREMENT_FREQUENCY, unit))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("測定頻度が最大文字数を1文字超えるとき、IllegalArgumentExceptionとなる")
    void shouldRejectTooLongMeasurementFrequency() {
      String frequency = "A".repeat(ReleaseSuccessMetric.MEASUREMENT_FREQUENCY_MAX_LENGTH + 1);

      assertThatThrownBy(() -> define(NAME, TARGET_VALUE, MEASUREMENT_METHOD, frequency, UNIT))
          .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("測定頻度が英大文字とアンダースコア以外（小文字・記号・日本語ラベル）を含むとき、IllegalArgumentExceptionとなる")
    void shouldRejectNonCodeMeasurementFrequency() {
      assertThatThrownBy(() -> define(NAME, TARGET_VALUE, MEASUREMENT_METHOD, "weekly", UNIT))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> define(NAME, TARGET_VALUE, MEASUREMENT_METHOD, "WEEK-LY", UNIT))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> define(NAME, TARGET_VALUE, MEASUREMENT_METHOD, "週次", UNIT))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }
}
