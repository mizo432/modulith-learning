package undecided.agiloom.outcomeAdaptation.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review のデモ対象インクリメント（INF-SR-04、UC-SR-002 基本フロー5・6）。
 *
 * <p>{@link SprintReview} 集約の一部で、Sprint Review と一緒に保存する。デモ対象にできるのは対象 Sprint の
 * 完了（DONE）の Sprint Backlog 項目だけで（UC-SR-002 制約3）、項目は他モジュール（sprintExecution）の
 * 管理対象のため ID で参照する。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "sprint_review_demo_targets",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_sprint_review_demo_targets_name",
          columnNames = {"sprint_review_id", "increment_name"})
    })
@Getter
public class SprintReviewDemoTarget {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected SprintReviewDemoTarget() {}

  /** インクリメント名（increment_name）の最大文字数。 */
  public static final int INCREMENT_NAME_MAX_LENGTH = 200;

  /** デモ対象の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** インクリメント名（必須）。 */
  @Column(name = "increment_name", nullable = false, length = INCREMENT_NAME_MAX_LENGTH)
  protected String incrementName;

  /** 説明（任意）。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String description;

  /** デモ対象の Sprint Backlog 項目の ID。 */
  @Column(name = "sprint_backlog_item_id", nullable = false)
  protected SnowflakeId sprintBacklogItemId;

  private SprintReviewDemoTarget(
      SnowflakeId id,
      String incrementName,
      @Nullable String description,
      SnowflakeId sprintBacklogItemId) {
    this.id = id;
    this.incrementName = incrementName;
    this.description = description;
    this.sprintBacklogItemId = sprintBacklogItemId;
  }

  /**
   * デモ対象を作成する。
   *
   * @param id デモ対象の ID
   * @param incrementName インクリメント名
   * @param description 説明（任意）
   * @param sprintBacklogItemId デモ対象の Sprint Backlog 項目の ID
   * @return デモ対象
   */
  public static SprintReviewDemoTarget create(
      SnowflakeId id,
      String incrementName,
      @Nullable String description,
      SnowflakeId sprintBacklogItemId) {
    return new SprintReviewDemoTarget(id, incrementName, description, sprintBacklogItemId);
  }
}
