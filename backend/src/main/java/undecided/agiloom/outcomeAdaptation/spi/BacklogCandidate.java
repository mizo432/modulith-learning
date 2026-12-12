package undecided.agiloom.outcomeAdaptation.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログ候補（INF-SR-07、UC-SR-010）。
 *
 * <p>Reviewフィードバックとは別の集約として outcomeAdaptation の中に保存し、元のフィードバックを ID で参照する（制約1）。
 * 1 つのフィードバックから複数の候補を作れる（INF-SR-07 フィードバックとは多対1）。requirementBacklog のバックログには登録せず、
 * 作成したことを EVT-SR-010（{@link BacklogCandidateCreated}）で知らせる。候補を更新する操作はないため、更新日時は持たない。
 */
@Entity
@Table(schema = "undecided_ag", name = "sprint_review_backlog_candidates")
@Getter
public class BacklogCandidate {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected BacklogCandidate() {}

  /** 種類（type）コード値の最大文字数（区分値 VARCHAR(20)、ADR-002）。 */
  public static final int TYPE_MAX_LENGTH = 20;

  /**
   * タイトルの最大文字数（項目辞書の名称 VARCHAR(200)、ADR-002）。EVT-SR-010 の 255 文字は正本でないため採らない。
   */
  public static final int TITLE_MAX_LENGTH = 200;

  /** 優先順位の下限（1 が最も高い）。 */
  public static final int PRIORITY_MIN = 1;

  /** バックログ候補の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 元のフィードバックの ID。 */
  @Column(name = "feedback_id", nullable = false, updatable = false)
  protected SnowflakeId feedbackId;

  /** 種類。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = TYPE_MAX_LENGTH)
  protected BacklogCandidateType type;

  /** タイトル。 */
  @Column(nullable = false, length = TITLE_MAX_LENGTH)
  protected String title;

  /** 説明（任意、上限なし）。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String description;

  /** 優先順位（必須、UC-SR-010 基本フロー7・制約2）。 */
  @Column(nullable = false)
  protected int priority;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  private BacklogCandidate(
      SnowflakeId id,
      SnowflakeId feedbackId,
      BacklogCandidateType type,
      String title,
      @Nullable String description,
      int priority,
      LocalDateTime createdAt) {
    this.id = id;
    this.feedbackId = feedbackId;
    this.type = type;
    this.title = title;
    this.description = description;
    this.priority = priority;
    this.createdAt = createdAt;
  }

  /**
   * フィードバックからバックログ候補を作成する（UC-SR-010 基本フロー3〜8）。操作者の権限、フィードバックが対象の Sprint Review に
   * 属すること、対応方針が ADD_BACKLOG であることの検証は呼び出し側で行う。
   *
   * @param id バックログ候補の ID
   * @param feedbackId 元のフィードバックの ID
   * @param type 種類
   * @param title タイトル
   * @param description 説明（任意）
   * @param priority 優先順位
   * @param createdAt 作成日時
   * @return 作成したバックログ候補
   * @throws NullPointerException ID・フィードバック ID・種類・タイトル・作成日時のいずれかが null の場合
   * @throws IllegalArgumentException タイトルが空白か最大文字数を超える、または優先順位が下限を下回る場合
   */
  public static BacklogCandidate create(
      SnowflakeId id,
      SnowflakeId feedbackId,
      BacklogCandidateType type,
      String title,
      @Nullable String description,
      int priority,
      LocalDateTime createdAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(feedbackId, "feedbackId");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(createdAt, "createdAt");
    if (title.isBlank()) {
      throw new IllegalArgumentException("Backlog candidate title is required");
    }
    if (title.length() > TITLE_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Backlog candidate title must be at most " + TITLE_MAX_LENGTH + " characters");
    }
    if (priority < PRIORITY_MIN) {
      throw new IllegalArgumentException(
          "Backlog candidate priority must be at least " + PRIORITY_MIN + ": " + priority);
    }
    return new BacklogCandidate(id, feedbackId, type, title, description, priority, createdAt);
  }
}
