package undecided.agiloom.outcomeAdaptation.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.CascadeType;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review エンティティ（INF-SR-01）。
 *
 * <p>1 つの Sprint に対して 1 つだけ作成する（INF-SR-01 の単一性、UC-SR-001 制約2）。
 * 対象 Sprint は他モジュール（sprintExecution）の管理対象のため、ID で参照する。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "sprint_reviews",
    uniqueConstraints = {
      @UniqueConstraint(name = "uk_sprint_reviews_sprint", columnNames = {"sprint_id"})
    })
@Getter
public class SprintReview {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected SprintReview() {}

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** Sprint Review の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 対象 Sprint の ID。一意制約により Sprint ごとに 1 つだけ作成できる。 */
  @Column(name = "sprint_id", nullable = false)
  protected SnowflakeId sprintId;

  /** 開催日。 */
  @Column(name = "review_date", nullable = false)
  protected LocalDate reviewDate;

  /** 状態（INF-SR-11）。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  protected SprintReviewStatus status;

  /** 成果（任意、UC-SR-002）。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String summary;

  /** デモ対象インクリメント（INF-SR-04、UC-SR-002）。 */
  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
  @JoinColumn(name = "sprint_review_id", nullable = false, updatable = false)
  protected List<SprintReviewDemoTarget> demoTargets = new ArrayList<>();

  /** 未完了の Sprint Backlog 項目とその理由（UC-SR-002 代替フロー4a・制約2）。 */
  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
  @JoinColumn(name = "sprint_review_id", nullable = false, updatable = false)
  protected List<SprintReviewIncompleteItem> incompleteItems = new ArrayList<>();

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** 論理削除日時。null の場合は未削除。 */
  @Column(name = "deleted_at")
  protected @Nullable LocalDateTime deletedAt;

  private SprintReview(
      SnowflakeId id,
      SnowflakeId sprintId,
      LocalDate reviewDate,
      SprintReviewStatus status,
      LocalDateTime now) {
    this.id = id;
    this.sprintId = sprintId;
    this.reviewDate = reviewDate;
    this.status = status;
    this.createdAt = now;
    this.updatedAt = now;
  }

  /**
   * Sprint Review を開始する（UC-SR-001）。状態は準備中（PREPARING）になる。
   *
   * @param id Sprint Review の ID
   * @param sprintId 対象 Sprint の ID
   * @param reviewDate 開催日
   * @param now 作成日時
   * @return 準備中の Sprint Review
   */
  public static SprintReview start(
      SnowflakeId id, SnowflakeId sprintId, LocalDate reviewDate, LocalDateTime now) {
    return new SprintReview(id, sprintId, reviewDate, SprintReviewStatus.PREPARING, now);
  }

  /**
   * Sprint Review を準備する（UC-SR-002）。準備中（PREPARING）のときだけ準備でき、状態は準備完了（PREPARED）になる。
   *
   * <p>準備内容と Sprint Backlog との照合は呼び出し側で行う。
   *
   * @param summary 成果（任意）
   * @param demoTargets デモ対象インクリメント
   * @param incompleteItems 未完了の Sprint Backlog 項目とその理由
   * @param now 準備日時
   * @throws IllegalStateException 準備中でない場合（何も変更しない、TR-SR-02）
   */
  public void prepare(
      @Nullable String summary,
      List<SprintReviewDemoTarget> demoTargets,
      List<SprintReviewIncompleteItem> incompleteItems,
      LocalDateTime now) {
    requirePreparable();
    this.summary = summary;
    this.demoTargets.addAll(demoTargets);
    this.incompleteItems.addAll(incompleteItems);
    this.status = SprintReviewStatus.PREPARED;
    this.updatedAt = now;
  }

  /**
   * 準備できる状態か（準備中 PREPARING か）を検証する（UC-SR-002、TR-SR-02）。
   *
   * <p>準備内容の照合より前に状態の不整合を返すため、呼び出し側が {@link #prepare} の前にも使う。
   *
   * @throws IllegalStateException 準備中でない場合
   */
  public void requirePreparable() {
    if (status != SprintReviewStatus.PREPARING) {
      throw new IllegalStateException(
          "Sprint Review can only be prepared while preparing: sprint "
              + sprintId.value()
              + " is "
              + status);
    }
  }

  /** デモ対象インクリメントを返す（変更不可）。 */
  public List<SprintReviewDemoTarget> getDemoTargets() {
    return Collections.unmodifiableList(demoTargets);
  }

  /** 未完了の Sprint Backlog 項目とその理由を返す（変更不可）。 */
  public List<SprintReviewIncompleteItem> getIncompleteItems() {
    return Collections.unmodifiableList(incompleteItems);
  }
}
