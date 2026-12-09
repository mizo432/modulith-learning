package undecided.agiloom.productDiscovery.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標エンティティ（INF-DIS-09）。
 *
 * <p>Product Goal の達成を測る指標の定義・基準値・目標値・データ元・更新頻度を記録します。1つの成功指標は1つの Product Goal に
 * 属します（ID で参照、物理データモデル）。桁数は 2_RDRASpec の項目辞書（2.3 success_metric）に、定義の必須性は UC-DIS-020
 * の制約 1 に従います。更新頻度はカテゴリー（ADR-004）のコード値を保持し、処理の分岐には使用しません。
 */
@Entity
@Table(schema = "undecided_ag", name = "success_metrics")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class SuccessMetric {

  /** 指標名の最大文字数（項目辞書 2.3）。 */
  public static final int NAME_MAX_LENGTH = 100;

  /** 単位の最大文字数（項目辞書 2.3）。 */
  public static final int UNIT_MAX_LENGTH = 20;

  /** データ元の最大文字数（項目辞書 2.3）。 */
  public static final int DATA_SOURCE_MAX_LENGTH = 200;

  /** 更新頻度（カテゴリーコード）の最大文字数（項目辞書 2.3）。 */
  public static final int CATEGORY_CODE_MAX_LENGTH = 50;

  /** カテゴリーコードの文字セット（項目辞書 1.1 CS-CODE）。 */
  public static final Pattern CATEGORY_CODE_PATTERN = Pattern.compile("^[A-Z_]+$");

  /** 基準値・目標値の全体桁数（項目辞書 2.3 NUMERIC(20,4)）。 */
  public static final int METRIC_VALUE_PRECISION = 20;

  /** 基準値・目標値の小数部桁数（項目辞書 2.3 NUMERIC(20,4)）。 */
  public static final int METRIC_VALUE_SCALE = 4;

  /** 基準値・目標値の整数部桁数（項目辞書 2.3 整数部16桁）。 */
  public static final int METRIC_VALUE_INTEGER_DIGITS = METRIC_VALUE_PRECISION - METRIC_VALUE_SCALE;

  /** 成功指標の一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 所属する Product Goal の ID。 */
  @Column(name = "product_goal_id", nullable = false, updatable = false)
  protected SnowflakeId productGoalId;

  /** 指標名。 */
  @Column(nullable = false, length = NAME_MAX_LENGTH)
  protected String name;

  /** 指標の定義。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String definition;

  /** 単位。 */
  @Column(length = UNIT_MAX_LENGTH)
  @Nullable protected String unit;

  /** 基準値。 */
  @Column(precision = METRIC_VALUE_PRECISION, scale = METRIC_VALUE_SCALE)
  @Nullable protected BigDecimal baseline;

  /** 目標値。 */
  @Column(name = "target_value", precision = METRIC_VALUE_PRECISION, scale = METRIC_VALUE_SCALE)
  @Nullable protected BigDecimal targetValue;

  /** データ元。 */
  @Column(name = "data_source", length = DATA_SOURCE_MAX_LENGTH)
  @Nullable protected String dataSource;

  /** 更新頻度（カテゴリーコード）。 */
  @Column(name = "update_frequency", length = CATEGORY_CODE_MAX_LENGTH)
  @Nullable protected String updateFrequency;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /**
   * 成功指標の所属 Product Goal 以外の項目を更新します（UC-DIS-021）。所属 Product Goal と登録日時は変更しません。入力の検証は呼び出し側で行います。
   *
   * @param name 指標名
   * @param definition 指標の定義
   * @param unit 単位
   * @param baseline 基準値
   * @param targetValue 目標値
   * @param dataSource データ元
   * @param updateFrequency 更新頻度（カテゴリーコード）
   * @param updatedAt 更新日時
   */
  public void update(
      String name,
      String definition,
      @Nullable String unit,
      @Nullable BigDecimal baseline,
      @Nullable BigDecimal targetValue,
      @Nullable String dataSource,
      @Nullable String updateFrequency,
      LocalDateTime updatedAt) {
    this.name = name;
    this.definition = definition;
    this.unit = unit;
    this.baseline = baseline;
    this.targetValue = targetValue;
    this.dataSource = dataSource;
    this.updateFrequency = updateFrequency;
    this.updatedAt = updatedAt;
  }
}
