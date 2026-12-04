package undecided.agiloom.requirementBacklog.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 意思決定エンティティ（INF-BL-05 意思決定）。
 *
 * <p>スクラムチームで行われた意思決定を表します。決定内容・根拠・決定者が必須で、
 * 決定内容は2000文字以内です（UC-BL-022）。影響範囲は任意です。
 * 記録はプロダクトオーナーのみが行えます。
 *
 * <p>インスタンスは {@code @Builder} を使用して作成します。
 */
@Entity
@Table(schema = "undecided_ag", name = "decisions")
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Decision {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected Decision() {}

  /** 決定内容の最大長。 */
  public static final int CONTENT_MAX_LENGTH = 2000;

  /** 意思決定の一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 所属するスクラムチームのID。他領域のエンティティは参照せず、IDのみを保持する。 */
  @Column(name = "scrum_team_id", nullable = false)
  protected SnowflakeId scrumTeamId;

  /** 決定内容（必須、最大2000文字）。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String content;

  /** 根拠（必須）。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String rationale;

  /** 決定者の従業員ID。 */
  @Column(name = "decider_employee_id", nullable = false)
  protected SnowflakeId deciderEmployeeId;

  /** 影響範囲（任意）。 */
  @Column(name = "impact_scope", columnDefinition = "TEXT")
  protected @Nullable String impactScope;

  /** 記録した従業員のID（プロダクトオーナー）。 */
  @Column(name = "recorder_employee_id", nullable = false)
  protected SnowflakeId recorderEmployeeId;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** 楽観ロック用のバージョン番号。JPAが管理するフィールドであり、ビルダーでは設定しない。 */
  @Version
  @Column(name = "version")
  protected @Nullable Integer version;

  /**
   * 意思決定をビルダーパターンで構築します。
   *
   * <p>ビルダーの {@code build()} 時に {@code createdAt}・{@code updatedAt} が未設定の場合は例外をスローします。
   */
  @Builder(builderMethodName = "builder")
  private static Decision build(
      SnowflakeId id,
      SnowflakeId scrumTeamId,
      String content,
      String rationale,
      SnowflakeId deciderEmployeeId,
      @Nullable String impactScope,
      SnowflakeId recorderEmployeeId,
      LocalDateTime createdAt,
      LocalDateTime updatedAt) {
    Decision decision = new Decision();
    decision.id = id;
    decision.scrumTeamId = scrumTeamId;
    decision.content = content;
    decision.rationale = rationale;
    decision.deciderEmployeeId = deciderEmployeeId;
    decision.impactScope = impactScope;
    decision.recorderEmployeeId = recorderEmployeeId;
    decision.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    decision.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    return decision;
  }
}
