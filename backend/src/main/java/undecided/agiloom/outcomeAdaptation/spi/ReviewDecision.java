package undecided.agiloom.outcomeAdaptation.spi;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Review決定事項（INF-SR-08、UC-SR-012）。
 *
 * <p>Sprint Review とは別の集約として保存し、Sprint Review を ID で参照する。開催中に決定事項を順に追加しても（代替フロー2a）
 * Sprint Review の version を競合させないためである。継続確認事項（{@link ReviewAction}、INF-SR-09）はこの集約の一部として
 * 入力した順に保存する。議論内容は INF-SR-10 の別の情報にせず、決定事項の任意の項目として持つ（EVT-SR-012 で決定事項と同じ
 * イベントの属性のため）。更新する操作がないため、更新日時は持たない。
 */
@Entity
@Table(schema = "undecided_ag", name = "sprint_review_decisions")
@Getter
public class ReviewDecision {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected ReviewDecision() {}

  /** 決定事項の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 決定事項を記録した Sprint Review の ID。 */
  @Column(name = "sprint_review_id", nullable = false, updatable = false)
  protected SnowflakeId sprintReviewId;

  /** 決定事項（必須、上限なし）。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String decision;

  /** 決定理由（必須、UC-SR-012 制約1）。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String reason;

  /** Review 中の議論内容（任意）。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String discussion;

  /** 継続確認事項（0 件以上、入力した順）。 */
  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
  @JoinColumn(name = "decision_id", nullable = false, updatable = false)
  @OrderColumn(name = "action_order", nullable = false)
  protected List<ReviewAction> actions = new ArrayList<>();

  /** 記録した従業員の ID。 */
  @Column(name = "recorded_by", nullable = false, updatable = false)
  protected SnowflakeId recordedBy;

  /** 記録日時。 */
  @Column(name = "recorded_at", nullable = false, updatable = false)
  protected LocalDateTime recordedAt;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  private ReviewDecision(
      SnowflakeId id,
      SnowflakeId sprintReviewId,
      String decision,
      String reason,
      @Nullable String discussion,
      List<ReviewAction> actions,
      SnowflakeId recordedBy,
      LocalDateTime recordedAt) {
    this.id = id;
    this.sprintReviewId = sprintReviewId;
    this.decision = decision;
    this.reason = reason;
    this.discussion = discussion;
    this.actions.addAll(actions);
    this.recordedBy = recordedBy;
    this.recordedAt = recordedAt;
  }

  /**
   * 決定事項を記録する（UC-SR-012 基本フロー2〜7）。Sprint Review の状態と操作者の権限の検証は呼び出し側で行う。
   *
   * @param id 決定事項の ID
   * @param sprintReviewId 記録先の Sprint Review の ID
   * @param decision 決定事項
   * @param reason 決定理由
   * @param discussion 議論内容（任意）
   * @param actions 継続確認事項（なければ空、代替フロー4a）。この順で保存する
   * @param recordedBy 記録した従業員の ID
   * @param recordedAt 記録日時
   * @return 記録した決定事項
   * @throws NullPointerException ID・Sprint Review ID・決定事項・決定理由・継続確認事項・記録者・記録日時のいずれかが null の場合
   * @throws IllegalArgumentException 決定事項または決定理由が空白の場合
   */
  public static ReviewDecision record(
      SnowflakeId id,
      SnowflakeId sprintReviewId,
      String decision,
      String reason,
      @Nullable String discussion,
      List<ReviewAction> actions,
      SnowflakeId recordedBy,
      LocalDateTime recordedAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(sprintReviewId, "sprintReviewId");
    Objects.requireNonNull(decision, "decision");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(actions, "actions");
    Objects.requireNonNull(recordedBy, "recordedBy");
    Objects.requireNonNull(recordedAt, "recordedAt");
    if (decision.isBlank()) {
      throw new IllegalArgumentException("Review decision is required");
    }
    if (reason.isBlank()) {
      throw new IllegalArgumentException("Review decision reason is required");
    }
    return new ReviewDecision(
        id, sprintReviewId, decision, reason, discussion, actions, recordedBy, recordedAt);
  }

  /** 継続確認事項を入力した順で返す（変更不可）。 */
  public List<ReviewAction> getActions() {
    return List.copyOf(actions);
  }
}
