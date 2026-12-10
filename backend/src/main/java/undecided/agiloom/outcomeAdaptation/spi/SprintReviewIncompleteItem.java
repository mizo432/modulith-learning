package undecided.agiloom.outcomeAdaptation.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review で確認した未完了の Sprint Backlog 項目とその理由（UC-SR-002 代替フロー4a・制約2）。
 *
 * <p>{@link SprintReview} 集約の一部で、Sprint Review と一緒に保存する。項目は他モジュール
 * （sprintExecution）の管理対象のため ID で参照する。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "sprint_review_incomplete_items",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_sprint_review_incomplete_items_item",
          columnNames = {"sprint_review_id", "sprint_backlog_item_id"})
    })
@Getter
public class SprintReviewIncompleteItem {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected SprintReviewIncompleteItem() {}

  /** 未完了項目の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 未完了の Sprint Backlog 項目の ID。 */
  @Column(name = "sprint_backlog_item_id", nullable = false)
  protected SnowflakeId sprintBacklogItemId;

  /** 未完了の理由（必須）。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String reason;

  private SprintReviewIncompleteItem(SnowflakeId id, SnowflakeId sprintBacklogItemId, String reason) {
    this.id = id;
    this.sprintBacklogItemId = sprintBacklogItemId;
    this.reason = reason;
  }

  /**
   * 未完了項目を作成する。
   *
   * @param id 未完了項目の ID
   * @param sprintBacklogItemId 未完了の Sprint Backlog 項目の ID
   * @param reason 未完了の理由
   * @return 未完了項目
   */
  public static SprintReviewIncompleteItem create(
      SnowflakeId id, SnowflakeId sprintBacklogItemId, String reason) {
    return new SprintReviewIncompleteItem(id, sprintBacklogItemId, reason);
  }
}
