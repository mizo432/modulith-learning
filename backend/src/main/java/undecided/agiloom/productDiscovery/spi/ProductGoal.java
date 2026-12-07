package undecided.agiloom.productDiscovery.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Product Goalエンティティ（INF-DIS-02）。
 *
 * <p>プロダクト目標、期間、状態を管理します。複数のProduct Goalは1つのProduct Visionに属します（ID で参照）。
 */
@Entity
@Table(schema = "undecided_ag", name = "product_goals")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class ProductGoal {

  /** 目標名の最大文字数（UC-DIS-004 制約「目標は1000文字以内」）。 */
  public static final int TITLE_MAX_LENGTH = 1000;

  /** 目標説明の最大文字数（UC-DIS-004 制約「目標は1000文字以内」）。 */
  public static final int DESCRIPTION_MAX_LENGTH = 1000;

  /** Product Goalの一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 所属するProduct VisionのID。 */
  @Column(name = "product_vision_id", nullable = false)
  protected SnowflakeId productVisionId;

  /** 目標名。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String title;

  /** 目標説明。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String description;

  /** 開始日。 */
  @Column(name = "start_date", nullable = false)
  protected LocalDate startDate;

  /** 終了日。 */
  @Column(name = "end_date", nullable = false)
  protected LocalDate endDate;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  protected ProductGoalStatus status;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /**
   * Product Goalの内容と状態を更新する（UC-DIS-005）。
   *
   * <p>状態遷移図では UC-DIS-005 の遷移は 進行中 → 達成／見送り のみで、達成・見送りは終端状態である。
   * そのため終端状態の Product Goal は内容も含めて更新できず、遷移先に未設定は指定できない。
   *
   * @param title 目標名
   * @param description 目標説明
   * @param startDate 開始日
   * @param endDate 終了日
   * @param status 更新後の状態（進行中／達成／見送り）
   * @param updatedAt 更新日時
   * @throws IllegalStateException 現在の状態が達成・見送りの場合
   * @throws IllegalArgumentException 更新後の状態に未設定を指定した場合
   */
  public void update(
      String title,
      String description,
      LocalDate startDate,
      LocalDate endDate,
      ProductGoalStatus status,
      LocalDateTime updatedAt) {
    if (this.status == ProductGoalStatus.ACHIEVED || this.status == ProductGoalStatus.CANCELLED) {
      throw new IllegalStateException("Product Goal cannot be updated in status " + this.status);
    }
    if (status == ProductGoalStatus.NOT_SET) {
      throw new IllegalArgumentException("Product Goal status must not be changed to NOT_SET");
    }
    this.title = title;
    this.description = description;
    this.startDate = startDate;
    this.endDate = endDate;
    this.status = status;
    this.updatedAt = updatedAt;
  }
}
