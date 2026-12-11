package undecided.agiloom.outcomeAdaptation.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review のデモ対象インクリメント（INF-SR-04、UC-SR-002 基本フロー5・6）。
 *
 * <p>{@link SprintReview} 集約の一部で、Sprint Review と一緒に保存する。デモ対象にできるのは対象 Sprint の
 * 完了（DONE）の Sprint Backlog 項目だけで（UC-SR-002 制約3）、項目は他モジュール（sprintExecution）の
 * 管理対象のため ID で参照する。
 *
 * <p>インクリメントのデモ（UC-SR-006）では、説明・成否・実施結果・失敗の理由・実施日時を記録する（INF-SR-04 の操作は更新）。
 * デモしていないデモ対象は、成否・実施結果・失敗の理由・実施日時を持たない。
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

  /** デモの成否（demo_outcome）コード値の最大文字数。 */
  public static final int DEMO_OUTCOME_MAX_LENGTH = 20;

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

  /** デモの成否（UC-SR-006。デモしていなければ null）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "demo_outcome", length = DEMO_OUTCOME_MAX_LENGTH)
  protected @Nullable DemoOutcome demoOutcome;

  /** デモの実施結果（任意、UC-SR-006 基本フロー5）。 */
  @Column(name = "demo_result", columnDefinition = "TEXT")
  protected @Nullable String demoResult;

  /** デモの失敗の理由（成否が失敗のときだけ、UC-SR-006 代替フロー4a）。 */
  @Column(name = "failure_reason", columnDefinition = "TEXT")
  protected @Nullable String failureReason;

  /** デモの実施日時（デモしていなければ null）。 */
  @Column(name = "demonstrated_at")
  protected @Nullable LocalDateTime demonstratedAt;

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

  /**
   * デモの記録で上書きする（UC-SR-006）。成否と失敗の理由の照合は {@link SprintReview#demonstrate} で行う。
   *
   * @param newDescription 説明。null の場合は準備時の説明を残す
   * @param outcome デモの成否
   * @param result 実施結果（任意）
   * @param reason 失敗の理由（成否が失敗のときだけ）
   * @param now 実施日時
   */
  void recordDemo(
      @Nullable String newDescription,
      DemoOutcome outcome,
      @Nullable String result,
      @Nullable String reason,
      LocalDateTime now) {
    if (newDescription != null) {
      this.description = newDescription;
    }
    this.demoOutcome = outcome;
    this.demoResult = result;
    this.failureReason = reason;
    this.demonstratedAt = now;
  }
}
