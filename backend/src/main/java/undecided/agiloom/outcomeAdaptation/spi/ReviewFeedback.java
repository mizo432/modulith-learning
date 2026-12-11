package undecided.agiloom.outcomeAdaptation.spi;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Reviewフィードバック（INF-SR-05、UC-SR-007 記録、UC-SR-008 分類）。
 *
 * <p>Sprint Review とは別の集約として保存し（DDD モデル候補 AG-LR-05）、Sprint Review を ID で参照する。複数の参加者が同時に記録しても
 * Sprint Review の version を競合させないためである。関連する Story・Feature・Epic と添付資料の参照は、指定した順序で保持する。
 * 分類で更新されるため、フィードバック自身の version で楽観ロックする。
 */
@Entity
@Table(schema = "undecided_ag", name = "sprint_review_feedbacks")
@Getter
public class ReviewFeedback {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected ReviewFeedback() {}

  /** 発言者（speaker）の最大文字数（項目辞書の氏名 VARCHAR(100) に合わせた設計判断、ADR-002）。 */
  public static final int SPEAKER_MAX_LENGTH = 100;

  /** 関連先の種別（item_type）コード値の最大文字数。 */
  public static final int RELATED_ITEM_TYPE_MAX_LENGTH = 20;

  /** 分類（category）コード値の最大文字数（項目辞書の区分値 VARCHAR(20)、ADR-002）。 */
  public static final int CATEGORY_MAX_LENGTH = 20;

  /** フィードバックの一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** フィードバックを記録した Sprint Review の ID。 */
  @Column(name = "sprint_review_id", nullable = false, updatable = false)
  protected SnowflakeId sprintReviewId;

  /** 内容（必須）。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String content;

  /** 発言者（必須、UC-SR-007 制約3）。 */
  @Column(nullable = false, length = SPEAKER_MAX_LENGTH)
  protected String speaker;

  /** 補足（任意、UC-SR-007 基本フロー6）。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String supplement;

  /** 関連する Story・Feature・Epic（任意・複数、UC-SR-007 制約1・2）。 */
  @ElementCollection(fetch = FetchType.LAZY)
  @CollectionTable(
      schema = "undecided_ag",
      name = "sprint_review_feedback_related_items",
      joinColumns = @JoinColumn(name = "feedback_id"))
  @OrderColumn(name = "item_order")
  protected List<ReviewFeedbackRelatedItem> relatedItems = new ArrayList<>();

  /** 添付資料の参照（URL またはパス、任意・複数、UC-SR-007 基本フロー5）。 */
  @ElementCollection(fetch = FetchType.LAZY)
  @CollectionTable(
      schema = "undecided_ag",
      name = "sprint_review_feedback_attachments",
      joinColumns = @JoinColumn(name = "feedback_id"))
  @OrderColumn(name = "attachment_order")
  @Column(name = "location", nullable = false, columnDefinition = "TEXT")
  protected List<String> attachments = new ArrayList<>();

  /** 記録した従業員の ID。 */
  @Column(name = "recorded_by", nullable = false, updatable = false)
  protected SnowflakeId recordedBy;

  /** 記録日時。 */
  @Column(name = "recorded_at", nullable = false, updatable = false)
  protected LocalDateTime recordedAt;

  /** 分類（UC-SR-008、INF-SR-05 では任意）。記録した時点では未分類（null）。 */
  @Enumerated(EnumType.STRING)
  @Column(length = CATEGORY_MAX_LENGTH)
  protected @Nullable ReviewFeedbackCategory category;

  /** 分類日時。未分類なら null。 */
  @Column(name = "classified_at")
  protected @Nullable LocalDateTime classifiedAt;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  private ReviewFeedback(
      SnowflakeId id,
      SnowflakeId sprintReviewId,
      String content,
      String speaker,
      @Nullable String supplement,
      List<ReviewFeedbackRelatedItem> relatedItems,
      List<String> attachments,
      SnowflakeId recordedBy,
      LocalDateTime recordedAt) {
    this.id = id;
    this.sprintReviewId = sprintReviewId;
    this.content = content;
    this.speaker = speaker;
    this.supplement = supplement;
    this.relatedItems.addAll(relatedItems);
    this.attachments.addAll(attachments);
    this.recordedBy = recordedBy;
    this.recordedAt = recordedAt;
  }

  /**
   * フィードバックを記録する（UC-SR-007）。Sprint Review の状態と操作者の権限の検証は呼び出し側で行う。
   *
   * @param id フィードバックの ID
   * @param sprintReviewId 記録先の Sprint Review の ID
   * @param content 内容
   * @param speaker 発言者
   * @param supplement 補足（任意）
   * @param relatedItems 関連する Story・Feature・Epic（なければ空）
   * @param attachments 添付資料の参照（なければ空）
   * @param recordedBy 記録した従業員の ID
   * @param recordedAt 記録日時
   * @return 記録したフィードバック
   * @throws IllegalArgumentException 内容・発言者が空白、発言者が最大文字数を超える、または同じ種別・ID の関連が重複する場合
   */
  public static ReviewFeedback record(
      SnowflakeId id,
      SnowflakeId sprintReviewId,
      String content,
      String speaker,
      @Nullable String supplement,
      List<ReviewFeedbackRelatedItem> relatedItems,
      List<String> attachments,
      SnowflakeId recordedBy,
      LocalDateTime recordedAt) {
    if (content.isBlank()) {
      throw new IllegalArgumentException("Feedback content is required");
    }
    if (speaker.isBlank()) {
      throw new IllegalArgumentException("Feedback speaker is required");
    }
    if (speaker.length() > SPEAKER_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Feedback speaker must be at most " + SPEAKER_MAX_LENGTH + " characters");
    }
    requireNoDuplicate(relatedItems);
    return new ReviewFeedback(
        id,
        sprintReviewId,
        content,
        speaker,
        supplement,
        relatedItems,
        attachments,
        recordedBy,
        recordedAt);
  }

  private static void requireNoDuplicate(List<ReviewFeedbackRelatedItem> relatedItems) {
    Set<ReviewFeedbackRelatedItem> seen = new HashSet<>();
    for (ReviewFeedbackRelatedItem item : relatedItems) {
      if (!seen.add(item)) {
        throw new IllegalArgumentException(
            "Duplicate related item: " + item.itemType() + " " + item.itemId().value());
      }
    }
  }

  /**
   * フィードバックを分類する（UC-SR-008 基本フロー5〜7）。分類済みのものは、新しい分類と分類日時で上書きする（SR-04 操作1 分類変更）。
   * 操作者の権限と、フィードバックが対象の Sprint Review に属することの検証は呼び出し側で行う。
   *
   * @param category 分類
   * @param classifiedAt 分類日時
   */
  public void classify(ReviewFeedbackCategory category, LocalDateTime classifiedAt) {
    this.category = Objects.requireNonNull(category, "category");
    this.classifiedAt = Objects.requireNonNull(classifiedAt, "classifiedAt");
  }

  /** 関連する Story・Feature・Epic を指定した順序で返す（変更不可）。 */
  public List<ReviewFeedbackRelatedItem> getRelatedItems() {
    return List.copyOf(relatedItems);
  }

  /** 添付資料の参照を指定した順序で返す（変更不可）。 */
  public List<String> getAttachments() {
    return List.copyOf(attachments);
  }
}
