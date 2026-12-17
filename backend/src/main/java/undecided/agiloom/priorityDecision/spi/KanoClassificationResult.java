package undecided.agiloom.priorityDecision.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 要求項目の Kano 分類結果（INF-PR-03、UC-PR-005 Kano分類を行う）。
 *
 * <p>要求項目はバックログアイテム（requirementBacklog の管理対象）で、ID で参照する。1 つの要求項目に Kano 分類結果は 1 つだけで
 * （INF-PR-03 単一性、BR-PR-03）、分類し直すと同じ分類結果を更新する（INF-PR-03 分類済み → 分類済み、BUC-PR-02 アクティビティ6）。
 * 評価した担当者と日時を記録する（BUC-PR-02 制約2）。状態の列は持たず、分類結果がなければ未分類、あれば分類済みとする
 * （docs/plans/issue-1020-plan.md M6）。優先順位スコア（{@link PriorityScore}）とは別に持つ（M3）。
 *
 * <p>日時は集約にセットする時点でマイクロ秒に切り捨てる。PostgreSQL の timestamp はマイクロ秒までしか保持しないため、DB の往復で
 * 応答・イベントの日時が保存した値と食い違うのを防ぐ（D10）。Kano カテゴリの最大文字数は以下の定数を正とし、列定義とテストはこの定数を
 * 参照する（ADR-002）。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "kano_classification_results",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_kano_classification_results_backlog_item",
          columnNames = {"backlog_item_id"})
    })
@Getter
public class KanoClassificationResult {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected KanoClassificationResult() {}

  /** Kano カテゴリ（kano_category）コード値の最大文字数（項目辞書 2.8 Kano分類 VARCHAR(20)、D6）。 */
  public static final int KANO_CATEGORY_MAX_LENGTH = 20;

  /** Kano 分類結果の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 分類した要求項目（バックログアイテム）の ID。一意制約により要求項目ごとに 1 つだけ持つ。 */
  @Column(name = "backlog_item_id", nullable = false, updatable = false)
  protected SnowflakeId backlogItemId;

  /** Kano カテゴリ。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "kano_category", nullable = false, length = KANO_CATEGORY_MAX_LENGTH)
  protected KanoCategory kanoCategory;

  /** 評価者（最後に分類した従業員の ID）。 */
  @Column(name = "evaluated_by", nullable = false)
  protected SnowflakeId evaluatedBy;

  /** 評価日時（最後に分類した日時、マイクロ秒精度）。 */
  @Column(name = "evaluated_at", nullable = false)
  protected LocalDateTime evaluatedAt;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  /** 作成日時（初めて分類した日時）。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  private KanoClassificationResult(
      SnowflakeId id,
      SnowflakeId backlogItemId,
      KanoCategory kanoCategory,
      SnowflakeId evaluatedBy,
      LocalDateTime evaluatedAt) {
    this.id = id;
    this.backlogItemId = backlogItemId;
    this.kanoCategory = kanoCategory;
    this.evaluatedBy = evaluatedBy;
    this.evaluatedAt = evaluatedAt;
    this.createdAt = evaluatedAt;
    this.updatedAt = evaluatedAt;
  }

  /**
   * 分類結果のない要求項目を初めて分類する（UC-PR-005 基本フロー2〜5、INF-PR-03 未分類 → 分類済み）。評価日時はマイクロ秒に切り捨て、
   * 作成日時・更新日時も同じ値にする。操作者の権限と要求項目の存在の検証は呼び出し側で行う。
   *
   * @param id Kano 分類結果の ID
   * @param backlogItemId 分類する要求項目（バックログアイテム）の ID
   * @param kanoCategory Kano カテゴリ
   * @param evaluatedBy 分類した従業員の ID
   * @param evaluatedAt 評価日時
   * @return 分類済みの Kano 分類結果
   * @throws NullPointerException 引数のいずれかが null の場合
   */
  public static KanoClassificationResult classify(
      SnowflakeId id,
      SnowflakeId backlogItemId,
      KanoCategory kanoCategory,
      SnowflakeId evaluatedBy,
      LocalDateTime evaluatedAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(backlogItemId, "backlogItemId");
    Objects.requireNonNull(kanoCategory, "kanoCategory");
    Objects.requireNonNull(evaluatedBy, "evaluatedBy");
    Objects.requireNonNull(evaluatedAt, "evaluatedAt");
    return new KanoClassificationResult(
        id, backlogItemId, kanoCategory, evaluatedBy, truncateToMicros(evaluatedAt));
  }

  /**
   * 分類し直す（INF-PR-03 分類済み → 分類済み、BUC-PR-02 アクティビティ6「評価結果の更新」）。Kano カテゴリ・評価者・評価日時・
   * 更新日時を書き換え、ID・要求項目・作成日時は変えない。前回と同じカテゴリでも評価者と評価日時を記録し直す
   * （docs/plans/issue-1020-plan.md D8）。評価日時はマイクロ秒に切り捨てる。
   *
   * @param newKanoCategory Kano カテゴリ
   * @param newEvaluatedBy 分類した従業員の ID
   * @param newEvaluatedAt 評価日時
   * @throws NullPointerException 引数のいずれかが null の場合
   */
  public void reclassify(
      KanoCategory newKanoCategory, SnowflakeId newEvaluatedBy, LocalDateTime newEvaluatedAt) {
    Objects.requireNonNull(newKanoCategory, "kanoCategory");
    Objects.requireNonNull(newEvaluatedBy, "evaluatedBy");
    Objects.requireNonNull(newEvaluatedAt, "evaluatedAt");
    LocalDateTime truncated = truncateToMicros(newEvaluatedAt);
    this.kanoCategory = newKanoCategory;
    this.evaluatedBy = newEvaluatedBy;
    this.evaluatedAt = truncated;
    this.updatedAt = truncated;
  }

  /** PostgreSQL の timestamp が保持できるマイクロ秒精度に切り捨てる（D10）。 */
  private static LocalDateTime truncateToMicros(LocalDateTime dateTime) {
    return dateTime.truncatedTo(ChronoUnit.MICROS);
  }
}
