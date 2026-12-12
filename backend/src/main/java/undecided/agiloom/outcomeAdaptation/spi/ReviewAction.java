package undecided.agiloom.outcomeAdaptation.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Reviewアクション（INF-SR-09、UC-SR-012 の継続確認事項）。
 *
 * <p>{@link ReviewDecision} 集約の一部で、決定事項と一緒に保存する。次の Sprint Planning や Retrospective から参照できるよう
 * （UC-SR-012 制約2）、独自の ID を持ち、EVT-SR-012 で他のモジュールへ知らせる。担当者と期限は任意（UC-SR-012 基本フロー5）。
 * 状態（INF-SR-09 #6）は、取りうる値と遷移が定義されていないため持たない。更新する操作がないため、更新日時も持たない。
 */
@Entity
@Table(schema = "undecided_ag", name = "sprint_review_actions")
@Getter
public class ReviewAction {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected ReviewAction() {}

  /** 担当者（assignee）の最大文字数（項目辞書の氏名 VARCHAR(100) に合わせた設計判断、ADR-002）。 */
  public static final int ASSIGNEE_MAX_LENGTH = 100;

  /** Reviewアクションの一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 関連する Sprint Review の ID（INF-SR-09 #2）。 */
  @Column(name = "sprint_review_id", nullable = false, updatable = false)
  protected SnowflakeId sprintReviewId;

  /** 確認事項（必須、上限なし）。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String content;

  /** 担当者の名前（任意）。 */
  @Column(length = ASSIGNEE_MAX_LENGTH)
  protected @Nullable String assignee;

  /** 期限（任意）。 */
  @Column(name = "due_date")
  protected @Nullable LocalDate dueDate;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  private ReviewAction(
      SnowflakeId id,
      SnowflakeId sprintReviewId,
      String content,
      @Nullable String assignee,
      @Nullable LocalDate dueDate,
      LocalDateTime createdAt) {
    this.id = id;
    this.sprintReviewId = sprintReviewId;
    this.content = content;
    this.assignee = assignee;
    this.dueDate = dueDate;
    this.createdAt = createdAt;
  }

  /**
   * 継続確認事項を作成する（UC-SR-012 基本フロー4・5）。
   *
   * @param id Reviewアクションの ID
   * @param sprintReviewId 関連する Sprint Review の ID
   * @param content 確認事項
   * @param assignee 担当者の名前（任意）
   * @param dueDate 期限（任意）
   * @param createdAt 作成日時
   * @return 作成した継続確認事項
   * @throws NullPointerException ID・Sprint Review ID・確認事項・作成日時のいずれかが null の場合
   * @throws IllegalArgumentException 確認事項が空白、または担当者が最大文字数を超える場合
   */
  public static ReviewAction create(
      SnowflakeId id,
      SnowflakeId sprintReviewId,
      String content,
      @Nullable String assignee,
      @Nullable LocalDate dueDate,
      LocalDateTime createdAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(sprintReviewId, "sprintReviewId");
    Objects.requireNonNull(content, "content");
    Objects.requireNonNull(createdAt, "createdAt");
    if (content.isBlank()) {
      throw new IllegalArgumentException("Review action content is required");
    }
    if (assignee != null && assignee.length() > ASSIGNEE_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Review action assignee must be at most " + ASSIGNEE_MAX_LENGTH + " characters");
    }
    return new ReviewAction(id, sprintReviewId, content, assignee, dueDate, createdAt);
  }
}
