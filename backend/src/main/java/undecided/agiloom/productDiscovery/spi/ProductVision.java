package undecided.agiloom.productDiscovery.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Product Visionエンティティ（INF-DIS-01）。
 *
 * <p>プロダクトの対象者、課題、目指す将来像を定義するビジョンを管理します。 Product Visionはプロダクト全体で1つだけ作成できます（UC-DIS-001の前置条件）。
 */
@Entity
@Table(schema = "undecided_ag", name = "product_visions")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class ProductVision {

  /** 対象者の最大文字数。 */
  public static final int TARGET_USERS_MAX_LENGTH = 1000;

  /** 課題の最大文字数。 */
  public static final int PROBLEM_MAX_LENGTH = 1000;

  /** 目指す将来像の最大文字数。 */
  public static final int FUTURE_VISION_MAX_LENGTH = 1000;

  /** Product Visionの一意な識別子。 */
  @Id protected SnowflakeId id;

  /** プロダクトの対象者。 */
  @Column(name = "target_users", nullable = false, columnDefinition = "TEXT")
  protected String targetUsers;

  /** 解決しようとする課題。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String problem;

  /** 目指す将来像。 */
  @Column(name = "future_vision", nullable = false, columnDefinition = "TEXT")
  protected String futureVision;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  protected ProductVisionStatus status;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /**
   * Product Visionの内容を更新する（UC-DIS-002）。
   *
   * <p>状態遷移図では更新は Published → Updating → Published で、更新の完了後は PUBLISHED になる。
   *
   * @param targetUsers 対象者
   * @param problem 課題
   * @param futureVision 目指す将来像
   * @param updatedAt 更新日時
   */
  public void update(
      String targetUsers, String problem, String futureVision, LocalDateTime updatedAt) {
    this.targetUsers = targetUsers;
    this.problem = problem;
    this.futureVision = futureVision;
    this.status = ProductVisionStatus.PUBLISHED;
    this.updatedAt = updatedAt;
  }
}
