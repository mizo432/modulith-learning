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
 * 課題（UC-BL-001、INF-BL-12）。
 *
 * <p>従業員やプロダクトオーナーが登録する課題です。課題名、詳細、影響、背景、状態（VAR-BL-06）、緊急度（VAR-BL-07）を持ちます。
 */
@Entity
@Table(schema = "undecided_ag", name = "registered_issues")
@Getter
public class RegisteredIssue {

  public static final int TITLE_MAX_LENGTH = 200;
  public static final int DETAILS_MAX_LENGTH = 2000;

  @Id private SnowflakeId id;

  @Column(name = "scrum_team_id", nullable = false)
  private SnowflakeId scrumTeamId;

  @Column(name = "title", nullable = false, length = TITLE_MAX_LENGTH)
  private String title;

  @Column(name = "details", nullable = false, columnDefinition = "TEXT")
  private String details;

  @Column(name = "impact", columnDefinition = "TEXT")
  private @Nullable String impact;

  @Column(name = "background", columnDefinition = "TEXT")
  private @Nullable String background;

  /** 状態（区分値）。DBにはコード値のみを保持する（ADR-003）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 20)
  private RegisteredIssueStatus status;

  /** 緊急度（区分値）。DBにはコード値のみを保持する（ADR-003）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "urgency", length = 10)
  private @Nullable RegisteredIssueUrgency urgency;

  @Column(name = "registrant_employee_id", nullable = false)
  private SnowflakeId registrantEmployeeId;

  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  @Version
  @Column(name = "version")
  private @Nullable Integer version;

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected RegisteredIssue() {}

  @Builder(builderMethodName = "builder")
  private static RegisteredIssue build(
      @NonNull SnowflakeId id,
      @NonNull SnowflakeId scrumTeamId,
      @NonNull String title,
      @NonNull String details,
      @Nullable String impact,
      @Nullable String background,
      @Nullable RegisteredIssueStatus status,
      @Nullable RegisteredIssueUrgency urgency,
      @NonNull SnowflakeId registrantEmployeeId,
      @NonNull LocalDateTime createdAt,
      @NonNull LocalDateTime updatedAt) {
    RegisteredIssue issue = new RegisteredIssue();
    issue.id = id;
    issue.scrumTeamId = scrumTeamId;
    issue.title = title;
    issue.details = details;
    issue.impact = impact;
    issue.background = background;
    issue.status = status != null ? status : RegisteredIssueStatus.OPEN;
    issue.urgency = urgency;
    issue.registrantEmployeeId = registrantEmployeeId;
    issue.createdAt = Objects.requireNonNull(createdAt);
    issue.updatedAt = Objects.requireNonNull(updatedAt);
    return issue;
  }

  /**
   * 課題の内容を更新します（UC-BL-002）。
   *
   * <p>状態は VAR-BL-06 課題ステータスの遷移ルールに従い、遷移できない組み合わせは
   * {@link IllegalStateException} をスローします。緊急度は指定した値に置き換えます（null で解除）。
   *
   * @param title 課題名
   * @param details 詳細
   * @param impact 影響
   * @param background 背景
   * @param status 更新後の状態
   * @param urgency 更新後の緊急度（未設定にする場合は null）
   * @param updatedAt 更新日時
   */
  public void update(
      @NonNull String title,
      @NonNull String details,
      @Nullable String impact,
      @Nullable String background,
      @NonNull RegisteredIssueStatus status,
      @Nullable RegisteredIssueUrgency urgency,
      @NonNull LocalDateTime updatedAt) {
    if (!this.status.canTransitionTo(status)) {
      throw new IllegalStateException(
          "Cannot transition registered issue status from " + this.status + " to " + status);
    }
    this.title = title;
    this.details = details;
    this.impact = impact;
    this.background = background;
    this.status = status;
    this.urgency = urgency;
    this.updatedAt = Objects.requireNonNull(updatedAt);
  }
}
