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
 * 受入条件（UC-BL-015、INF-BL-02）。
 *
 * <p>バックログ項目に対して期待される振る舞いや境界条件を定義したものです。
 * 項目あたり複数件を定義できます。条件名と説明は必須で、各テキストは500文字以内です。
 */
@Entity
@Table(schema = "undecided_ag", name = "acceptance_criteria")
@Getter
public class AcceptanceCriterion {

  public static final int TEXT_MAX_LENGTH = 500;

  @Id private SnowflakeId id;

  @Column(name = "backlog_item_id", nullable = false)
  private SnowflakeId backlogItemId;

  @Column(name = "condition_name", nullable = false, length = TEXT_MAX_LENGTH)
  private String conditionName;

  @Column(name = "description", nullable = false, columnDefinition = "TEXT")
  private String description;

  @Column(name = "scenario", columnDefinition = "TEXT")
  private @Nullable String scenario;

  @Column(name = "expected_result", columnDefinition = "TEXT")
  private @Nullable String expectedResult;

  @Column(name = "created_at", nullable = false, updatable = false)
  private LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  private LocalDateTime updatedAt;

  @Version
  @Column(name = "version")
  private @Nullable Integer version;

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected AcceptanceCriterion() {}

  @Builder(builderMethodName = "builder")
  private static AcceptanceCriterion build(
      @NonNull SnowflakeId id,
      @NonNull SnowflakeId backlogItemId,
      @NonNull String conditionName,
      @NonNull String description,
      @Nullable String scenario,
      @Nullable String expectedResult,
      @NonNull LocalDateTime createdAt,
      @NonNull LocalDateTime updatedAt) {
    AcceptanceCriterion criterion = new AcceptanceCriterion();
    criterion.id = id;
    criterion.backlogItemId = backlogItemId;
    criterion.conditionName = conditionName;
    criterion.description = description;
    criterion.scenario = scenario;
    criterion.expectedResult = expectedResult;
    criterion.createdAt = Objects.requireNonNull(createdAt);
    criterion.updatedAt = Objects.requireNonNull(updatedAt);
    return criterion;
  }
}
