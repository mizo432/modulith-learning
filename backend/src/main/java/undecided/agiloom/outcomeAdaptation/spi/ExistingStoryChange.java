package undecided.agiloom.outcomeAdaptation.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 既存の Epic・Feature・Story の変更記録（UC-SR-011 基本フロー3〜8）。
 *
 * <p>対象項目の実体は他モジュール（requirementBacklog など）が保持するため、ここでは種別と ID だけで参照し、変更内容を
 * outcomeAdaptation の中に変更履歴として保存する（設計判断R1・R2）。変更の根拠のフィードバックを ID で参照する（基本フロー5、
 * 設計判断R5）。1 行が 1 項目への 1 回の変更で、記録した後は変更しない（制約2 変更履歴）。同じ項目を再び変更したときは新しい
 * 記録を追加する。
 */
@Entity
@Table(schema = "undecided_ag", name = "sprint_review_story_changes")
@Getter
public class ExistingStoryChange {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected ExistingStoryChange() {}

  /** 変更記録の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 変更の根拠のフィードバックの ID（基本フロー5）。 */
  @Column(name = "feedback_id", nullable = false, updatable = false)
  protected SnowflakeId feedbackId;

  /** 変更の対象の Epic・Feature・Story（種別と ID）。 */
  @Embedded protected ReviewFeedbackRelatedItem item;

  /** 変更内容（必須、TEXT・上限なし、設計判断R4）。 */
  @Column(name = "change_content", nullable = false, updatable = false, columnDefinition = "TEXT")
  protected String changeContent;

  /** 変更した従業員（PO）の ID。 */
  @Column(name = "changed_by", nullable = false, updatable = false)
  protected SnowflakeId changedBy;

  /** 変更日時。 */
  @Column(name = "changed_at", nullable = false, updatable = false)
  protected LocalDateTime changedAt;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  private ExistingStoryChange(
      SnowflakeId id,
      SnowflakeId feedbackId,
      ReviewFeedbackRelatedItem item,
      String changeContent,
      SnowflakeId changedBy,
      LocalDateTime changedAt) {
    this.id = id;
    this.feedbackId = feedbackId;
    this.item = item;
    this.changeContent = changeContent;
    this.changedBy = changedBy;
    this.changedAt = changedAt;
  }

  /**
   * 既存の項目への変更を記録する。操作者の権限、フィードバックの所属と対応方針の検証は呼び出し側で行う。
   *
   * @param id 変更記録の ID
   * @param feedbackId 変更の根拠のフィードバックの ID
   * @param item 変更の対象の Epic・Feature・Story
   * @param changeContent 変更内容
   * @param changedBy 変更した従業員の ID
   * @param changedAt 変更日時
   * @return 変更記録
   * @throws IllegalArgumentException 変更内容が空または空白だけの場合
   */
  public static ExistingStoryChange record(
      SnowflakeId id,
      SnowflakeId feedbackId,
      ReviewFeedbackRelatedItem item,
      String changeContent,
      SnowflakeId changedBy,
      LocalDateTime changedAt) {
    if (changeContent.isBlank()) {
      throw new IllegalArgumentException("Change content is required: " + item.itemType());
    }
    return new ExistingStoryChange(
        Objects.requireNonNull(id, "id"),
        Objects.requireNonNull(feedbackId, "feedbackId"),
        Objects.requireNonNull(item, "item"),
        changeContent,
        Objects.requireNonNull(changedBy, "changedBy"),
        Objects.requireNonNull(changedAt, "changedAt"));
  }
}
