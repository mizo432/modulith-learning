package undecided.agiloom.releaseManagement.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースの成功指標（INF-AD-05、UC-AD-010）。
 *
 * <p>1 つのリリース計画（INF-AD-01）に複数の成功指標が関連付く（多対1）。指標名が同じなら同じ成功指標とみなし（INF-AD-05 同一性）、
 * 同じ計画の中で指標名を一意にする（docs/plans/issue-783-plan.md R6）。初期状態は定義済。目標値は正の整数（UC-AD-010 制約2、R1）。
 * 測定頻度は処理の分岐に使わないカテゴリーのコード値で、形式と最大文字数だけを検証する（ADR-004、R5）。項目の最大文字数は定数を正とし、
 * 検証・列定義・テストはこの定数を参照する（ADR-002）。AG-01 の成功指標（productDiscovery の SuccessMetric、INF-DIS-09）とは別の情報。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "release_success_metrics",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_release_success_metrics_plan_name",
          columnNames = {"release_plan_id", "name"})
    })
@Getter
public class ReleaseSuccessMetric {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected ReleaseSuccessMetric() {}

  /** 指標名の最大文字数（資料に定めがないため EVT-AD-007 の制約に合わせる、docs/plans/issue-783-plan.md R4）。 */
  public static final int NAME_MAX_LENGTH = 255;

  /** 測定方法の最大文字数（資料に定めがないため EVT-AD-007 の制約に合わせる、docs/plans/issue-783-plan.md R4）。 */
  public static final int MEASUREMENT_METHOD_MAX_LENGTH = 500;

  /** 単位の最大文字数（資料に定めがないため EVT-AD-007 の制約に合わせる、docs/plans/issue-783-plan.md R4）。 */
  public static final int UNIT_MAX_LENGTH = 100;

  /** 測定頻度（カテゴリーのコード値）の最大文字数（AG-01 のカテゴリーコードの先例に合わせる、R5）。 */
  public static final int MEASUREMENT_FREQUENCY_MAX_LENGTH = 50;

  /** 測定頻度（カテゴリーのコード値）の形式。英大文字とアンダースコアだけ（ADR-004、R5）。 */
  public static final String MEASUREMENT_FREQUENCY_PATTERN = "^[A-Z_]+$";

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** 目標値の最小値（正の整数、UC-AD-010 制約2）。 */
  public static final long TARGET_VALUE_MIN = 1L;

  /** 目標値の最大桁数。JSON の数値として JavaScript で正確に扱える範囲（2^53 未満）に収める（docs/plans/issue-783-plan.md）。 */
  public static final int TARGET_VALUE_MAX_DIGITS = 15;

  /** 成功指標の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 関連付けたリリース計画の ID。 */
  @Column(name = "release_plan_id", nullable = false, updatable = false)
  protected SnowflakeId releasePlanId;

  /** 指標名（必須。計画の中で一意）。 */
  @Column(nullable = false, updatable = false, length = NAME_MAX_LENGTH)
  protected String name;

  /** 目標値（必須、正の整数）。 */
  @Column(name = "target_value", nullable = false, updatable = false)
  protected long targetValue;

  /** 測定方法（必須）。 */
  @Column(
      name = "measurement_method",
      nullable = false,
      updatable = false,
      length = MEASUREMENT_METHOD_MAX_LENGTH)
  protected String measurementMethod;

  /** 測定頻度（必須。カテゴリーのコード値）。 */
  @Column(
      name = "measurement_frequency",
      nullable = false,
      updatable = false,
      length = MEASUREMENT_FREQUENCY_MAX_LENGTH)
  protected String measurementFrequency;

  /** 単位（必須）。 */
  @Column(nullable = false, updatable = false, length = UNIT_MAX_LENGTH)
  protected String unit;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  protected ReleaseSuccessMetricStatus status;

  /** 作成者（定義した従業員の ID）。 */
  @Column(name = "created_by", nullable = false, updatable = false)
  protected SnowflakeId createdBy;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  private ReleaseSuccessMetric(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String name,
      long targetValue,
      String measurementMethod,
      String measurementFrequency,
      String unit,
      SnowflakeId createdBy,
      LocalDateTime createdAt) {
    this.id = id;
    this.releasePlanId = releasePlanId;
    this.name = name;
    this.targetValue = targetValue;
    this.measurementMethod = measurementMethod;
    this.measurementFrequency = measurementFrequency;
    this.unit = unit;
    this.status = ReleaseSuccessMetricStatus.DEFINED;
    this.createdBy = createdBy;
    this.createdAt = createdAt;
    this.updatedAt = createdAt;
  }

  /**
   * 成功指標を定義する（UC-AD-010 基本フロー4・5）。状態は定義済（初期状態）になり、更新日時は作成日時になる。操作者の権限と
   * 指標名の一意性の検証は呼び出し側で行う。
   *
   * @param id 成功指標の ID
   * @param releasePlanId 関連付けるリリース計画の ID
   * @param name 指標名
   * @param targetValue 目標値（1 以上）
   * @param measurementMethod 測定方法
   * @param measurementFrequency 測定頻度（英大文字とアンダースコアのコード値）
   * @param unit 単位
   * @param createdBy 定義した従業員の ID
   * @param createdAt 作成日時
   * @return 定義済の成功指標
   * @throws NullPointerException 目標値以外の引数のいずれかが null の場合
   * @throws IllegalArgumentException 文字列項目が空白の場合、最大文字数を超える場合、測定頻度がコード値の形式でない場合、目標値が
   *     1 未満の場合
   */
  public static ReleaseSuccessMetric define(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String name,
      long targetValue,
      String measurementMethod,
      String measurementFrequency,
      String unit,
      SnowflakeId createdBy,
      LocalDateTime createdAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(releasePlanId, "releasePlanId");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(measurementMethod, "measurementMethod");
    Objects.requireNonNull(measurementFrequency, "measurementFrequency");
    Objects.requireNonNull(unit, "unit");
    Objects.requireNonNull(createdBy, "createdBy");
    Objects.requireNonNull(createdAt, "createdAt");
    ReleaseTextRules.requireText(name, "Name", NAME_MAX_LENGTH);
    ReleaseTextRules.requireText(
        measurementMethod, "Measurement method", MEASUREMENT_METHOD_MAX_LENGTH);
    ReleaseTextRules.requireText(
        measurementFrequency, "Measurement frequency", MEASUREMENT_FREQUENCY_MAX_LENGTH);
    if (!measurementFrequency.matches(MEASUREMENT_FREQUENCY_PATTERN)) {
      throw new IllegalArgumentException(
          "Measurement frequency must consist of uppercase letters and underscores");
    }
    ReleaseTextRules.requireText(unit, "Unit", UNIT_MAX_LENGTH);
    if (targetValue < TARGET_VALUE_MIN) {
      throw new IllegalArgumentException("Target value must be a positive integer");
    }
    return new ReleaseSuccessMetric(
        id,
        releasePlanId,
        name,
        targetValue,
        measurementMethod,
        measurementFrequency,
        unit,
        createdBy,
        createdAt);
  }
}
