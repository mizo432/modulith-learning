package undecided.agiloom.requirementBacklog.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Builder;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック（UC-BL-004、INF-BL-03）。
 *
 * <p>利用者からの意見・評価です。内容、分類（任意）、評価（任意）、関連する課題（任意）、状態を持ちます。
 * 状態は登録時は「新規」で、遷移は UC-BL-005 で扱います。
 */
@Entity
@Table(schema = "undecided_ag", name = "feedbacks")
@Getter
public class Feedback {

  public static final int CONTENT_MAX_LENGTH = 2000;

  public static final int HANDLING_REASON_MAX_LENGTH = 1000;

  @Id private SnowflakeId id;

  @Column(name = "scrum_team_id", nullable = false)
  private SnowflakeId scrumTeamId;

  @Column(name = "content", nullable = false, columnDefinition = "TEXT")
  private String content;

  @Column(name = "rating")
  private @Nullable Integer rating;

  @Column(name = "problem_id")
  private @Nullable SnowflakeId problemId;

  /** 分類（VAR-BL-08）。任意項目です。DBにはコード値のみを保持する（ADR-003）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "category", length = 30)
  private @Nullable FeedbackCategory category;

  /** 状態（区分値）。DBにはコード値のみを保持する（ADR-003）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private FeedbackStatus status;

  /** 判断理由（UC-BL-005）。対応状況とあわせて追跡する。 */
  @Column(name = "handling_reason", columnDefinition = "TEXT")
  private @Nullable String handlingReason;

  @Column(name = "submitter_employee_id", nullable = false)
  private SnowflakeId submitterEmployeeId;

  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  @Version
  @Column(name = "version")
  private @Nullable Integer version;

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected Feedback() {}

  @Builder(builderMethodName = "builder")
  private static Feedback build(
      @NonNull SnowflakeId id,
      @NonNull SnowflakeId scrumTeamId,
      @NonNull String content,
      @Nullable Integer rating,
      @Nullable SnowflakeId problemId,
      @Nullable FeedbackCategory category,
      @Nullable String handlingReason,
      @Nullable FeedbackStatus status,
      @NonNull SnowflakeId submitterEmployeeId,
      @NonNull LocalDateTime createdAt,
      @NonNull LocalDateTime updatedAt) {
    Feedback feedback = new Feedback();
    feedback.id = id;
    feedback.scrumTeamId = scrumTeamId;
    feedback.content = content;
    feedback.rating = rating;
    feedback.problemId = problemId;
    feedback.category = category;
    feedback.handlingReason = handlingReason;
    feedback.status = status != null ? status : FeedbackStatus.NEW;
    feedback.submitterEmployeeId = submitterEmployeeId;
    feedback.createdAt = Objects.requireNonNull(createdAt);
    feedback.updatedAt = Objects.requireNonNull(updatedAt);
    return feedback;
  }

  /**
   * 対応状況と判断理由を更新します（UC-BL-005）。
   *
   * @param status 新しい状態
   * @param handlingReason 判断理由（任意）
   * @param updatedAt 更新日時
   */
  public void updateStatus(
      @NonNull FeedbackStatus status,
      @Nullable String handlingReason,
      @NonNull LocalDateTime updatedAt) {
    this.status = Objects.requireNonNull(status);
    this.handlingReason = handlingReason;
    this.updatedAt = Objects.requireNonNull(updatedAt);
  }

  /**
   * 分類を更新します（UC-BL-005）。null を指定すると分類がクリアされます。
   *
   * @param category 新しい分類（任意）
   * @param updatedAt 更新日時
   */
  public void updateCategory(
      @Nullable FeedbackCategory category, @NonNull LocalDateTime updatedAt) {
    this.category = category;
    this.updatedAt = Objects.requireNonNull(updatedAt);
  }
}
