package undecided.agiloom.releaseManagement.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 利用状況（INF-AD-04、UC-AD-009）。
 *
 * <p>1 つの機能の 1 測定期間に対する利用状況は 1 つ（単一性・同一性は機能名＋測定期間）。初期状態は測定中で、許す遷移は測定中→完了だけ。
 * 完了は終端状態で、どの変更もできない。ES-07 から取得した値は切り詰め・補正せず、不正な値は拒否する（ES-07 制約「取得されたデータは
 * 正確に記録する」）。項目の最大文字数は定数を正とし、検証・列定義・テストはこの定数を参照する（ADR-002）。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "usages",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_usages_feature_period",
            columnNames = {"feature_name", "period_start", "period_end"}))
@Getter
public class Usage {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected Usage() {}

  /** 機能名の最大文字数（資料に定めがないため EVT-AD-006 の制約に合わせる、docs/plans/issue-782-plan.md W4）。 */
  public static final int FEATURE_NAME_MAX_LENGTH = 255;

  /** アクセス傾向の最大文字数（資料に定めがないため EVT-AD-006 の制約に合わせる、docs/plans/issue-782-plan.md W4）。 */
  public static final int ACCESS_TREND_MAX_LENGTH = 100;

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** 利用状況の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 利用状況の対象となる機能名（必須）。 */
  @Column(name = "feature_name", nullable = false, updatable = false, length = FEATURE_NAME_MAX_LENGTH)
  protected String featureName;

  /** 測定期間の開始日（必須）。 */
  @Column(name = "period_start", nullable = false, updatable = false)
  protected LocalDate periodStart;

  /** 測定期間の終了日（必須）。 */
  @Column(name = "period_end", nullable = false, updatable = false)
  protected LocalDate periodEnd;

  /** 利用頻度（機能の利用回数。任意）。 */
  @Column(name = "usage_count")
  protected @Nullable Integer usageCount;

  /** アクティブユーザー数（任意）。 */
  @Column(name = "active_user_count")
  protected @Nullable Integer activeUserCount;

  /** アクセス傾向（増加・横ばい・減少など。任意）。 */
  @Column(name = "access_trend", length = ACCESS_TREND_MAX_LENGTH)
  protected @Nullable String accessTrend;

  /** 平均利用時間（分。任意）。 */
  @Column(name = "average_usage_minutes")
  protected @Nullable Double averageUsageMinutes;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  protected UsageStatus status;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 更新日時（INF-AD-04 任意。測定中の間は null）。 */
  @Column(name = "updated_at")
  protected @Nullable LocalDateTime updatedAt;

  private Usage(
      SnowflakeId id,
      String featureName,
      LocalDate periodStart,
      LocalDate periodEnd,
      LocalDateTime createdAt) {
    this.id = id;
    this.featureName = featureName;
    this.periodStart = periodStart;
    this.periodEnd = periodEnd;
    this.usageCount = null;
    this.activeUserCount = null;
    this.accessTrend = null;
    this.averageUsageMinutes = null;
    this.status = UsageStatus.MEASURING;
    this.createdAt = createdAt;
    this.updatedAt = null;
  }

  /**
   * 利用状況の測定を始める（UC-AD-009 基本フロー3〜4）。状態は測定中（初期状態）、任意項目と更新日時は未設定になる。
   *
   * @param id 利用状況の ID
   * @param featureName 機能名
   * @param periodStart 測定期間開始
   * @param periodEnd 測定期間終了
   * @param createdAt 作成日時
   * @return 測定中の利用状況
   * @throws NullPointerException いずれかの引数が null の場合
   * @throws IllegalArgumentException 機能名が空白・最大文字数超過の場合、または測定期間の開始が終了より後の場合
   */
  public static Usage startMeasuring(
      SnowflakeId id,
      String featureName,
      LocalDate periodStart,
      LocalDate periodEnd,
      LocalDateTime createdAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(featureName, "featureName");
    Objects.requireNonNull(periodStart, "periodStart");
    Objects.requireNonNull(periodEnd, "periodEnd");
    Objects.requireNonNull(createdAt, "createdAt");
    ReleaseTextRules.requireText(featureName, "Feature name", FEATURE_NAME_MAX_LENGTH);
    if (periodStart.isAfter(periodEnd)) {
      throw new IllegalArgumentException("Period start must not be after period end");
    }
    return new Usage(id, featureName, periodStart, periodEnd, createdAt);
  }

  /**
   * ES-07 から取得した値を記録し、測定中から完了へ遷移して更新日時を記録する。状態を検証してから値を検証し、項目を書き換えるため、
   * 拒否した場合はどの項目も変わらない。
   *
   * @param usageCount 利用頻度（任意）。0 以上
   * @param activeUserCount アクティブユーザー数（任意）。0 以上
   * @param accessTrend アクセス傾向（任意）。空白だけなら未設定（null）にする
   * @param averageUsageMinutes 平均利用時間（分、任意）。0 以上の有限値
   * @param now 完了した日時
   * @throws IllegalStateException 測定中でない場合
   * @throws IllegalArgumentException 値が負数・有限でない場合、またはアクセス傾向が最大文字数を超える場合
   */
  public void complete(
      @Nullable Integer usageCount,
      @Nullable Integer activeUserCount,
      @Nullable String accessTrend,
      @Nullable Double averageUsageMinutes,
      LocalDateTime now) {
    Objects.requireNonNull(now, "now");
    requireMeasuring();
    requireNonNegative(usageCount, "Usage count");
    requireNonNegative(activeUserCount, "Active user count");
    if (averageUsageMinutes != null
        && (!Double.isFinite(averageUsageMinutes) || averageUsageMinutes < 0)) {
      throw new IllegalArgumentException(
          "Average usage minutes must be a finite non-negative number");
    }
    String normalizedAccessTrend =
        ReleaseTextRules.normalizeOptionalText(
            accessTrend, "Access trend", ACCESS_TREND_MAX_LENGTH);
    this.usageCount = usageCount;
    this.activeUserCount = activeUserCount;
    this.accessTrend = normalizedAccessTrend;
    this.averageUsageMinutes = averageUsageMinutes;
    this.status = UsageStatus.COMPLETED;
    this.updatedAt = now;
  }

  /** 測定中であることを確かめる。完了（終端状態）からの変更はすべて拒否する。 */
  private void requireMeasuring() {
    if (status != UsageStatus.MEASURING) {
      throw new IllegalStateException(
          "Usage cannot change in status " + status + ": usage " + id.value());
    }
  }

  private static void requireNonNegative(@Nullable Integer value, String label) {
    if (value != null && value < 0) {
      throw new IllegalArgumentException(label + " must not be negative");
    }
  }
}
