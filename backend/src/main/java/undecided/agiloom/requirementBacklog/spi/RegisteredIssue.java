package undecided.agiloom.requirementBacklog.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * <p>従業員やプロダクトオーナーが登録する課題です。課題名、詳細、影響、背景を持ちます。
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
  private String impact;

  @Column(name = "background", columnDefinition = "TEXT")
  private String background;

  @Column(name = "registrant_employee_id", nullable = false)
  private SnowflakeId registrantEmployeeId;

  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  @Version
  @Column(name = "version")
  private Integer version;

  protected RegisteredIssue() {}

  @Builder(builderMethodName = "builder")
  private static RegisteredIssue build(
      @NonNull SnowflakeId id,
      @NonNull SnowflakeId scrumTeamId,
      @NonNull String title,
      @NonNull String details,
      @Nullable String impact,
      @Nullable String background,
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
    issue.registrantEmployeeId = registrantEmployeeId;
    issue.createdAt = Objects.requireNonNull(createdAt);
    issue.updatedAt = Objects.requireNonNull(updatedAt);
    return issue;
  }

  /**
   * 課題の内容を更新します（UC-BL-002）。
   *
   * @param title 課題名
   * @param details 詳細
   * @param impact 影響
   * @param background 背景
   * @param updatedAt 更新日時
   */
  public void update(
      @NonNull String title,
      @NonNull String details,
      @Nullable String impact,
      @Nullable String background,
      @NonNull LocalDateTime updatedAt) {
    this.title = title;
    this.details = details;
    this.impact = impact;
    this.background = background;
    this.updatedAt = Objects.requireNonNull(updatedAt);
  }
}
