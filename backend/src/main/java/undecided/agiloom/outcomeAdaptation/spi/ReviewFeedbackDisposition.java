package undecided.agiloom.outcomeAdaptation.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック対応方針（INF-SR-06、UC-SR-009）。
 *
 * <p>Reviewフィードバックとは別の集約として保存し（DDD モデル候補 AG-LR-06）、フィードバックを ID で参照する。フィードバックごとに
 * 1 件だけ持ち（INF-SR-06 単一性）、決め直したときは同じ対応方針を上書きする。保留状態は別の状態を持たず、対応方針
 * {@link ReviewFeedbackDispositionType#NEED_INFO} で表す（代替フロー6b）。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "sprint_review_feedback_dispositions",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_sprint_review_feedback_dispositions_feedback",
            columnNames = "feedback_id"))
@Getter
public class ReviewFeedbackDisposition {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected ReviewFeedbackDisposition() {}

  /** 対応方針（disposition）コード値の最大文字数（区分値 VARCHAR(20)、ADR-002）。 */
  public static final int DISPOSITION_MAX_LENGTH = 20;

  /**
   * 確認対象者（confirmation_target）の最大文字数（ADR-002）。外部のステークホルダーも含み得るため、発言者
   * （{@link ReviewFeedback#SPEAKER_MAX_LENGTH}）と同じ扱いにする。
   */
  public static final int CONFIRMATION_TARGET_MAX_LENGTH = 100;

  /** 対応方針の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 対応方針を決めたフィードバックの ID。 */
  @Column(name = "feedback_id", nullable = false, updatable = false)
  protected SnowflakeId feedbackId;

  /** 対応方針。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = DISPOSITION_MAX_LENGTH)
  protected ReviewFeedbackDispositionType disposition;

  /** 判断理由（すべての方針で必須、UC-SR-009 基本フロー7・制約2）。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String reason;

  /** 確認対象者（NEED_INFO のときだけ記録する、代替フロー6b）。 */
  @Column(name = "confirmation_target", length = CONFIRMATION_TARGET_MAX_LENGTH)
  protected @Nullable String confirmationTarget;

  /** 確認事項（NEED_INFO のときだけ記録する、代替フロー6b）。 */
  @Column(name = "confirmation_items", columnDefinition = "TEXT")
  protected @Nullable String confirmationItems;

  /** 判断した従業員（PO）の ID。決め直したときは、決め直した従業員にする。 */
  @Column(name = "decided_by", nullable = false)
  protected SnowflakeId decidedBy;

  /** 作成日時（初めて決定した日時）。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 更新日時（最後に決め直した日時）。決め直していなければ null。 */
  @Column(name = "updated_at")
  protected @Nullable LocalDateTime updatedAt;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  private ReviewFeedbackDisposition(
      SnowflakeId id,
      SnowflakeId feedbackId,
      ReviewFeedbackDispositionType disposition,
      String reason,
      @Nullable String confirmationTarget,
      @Nullable String confirmationItems,
      SnowflakeId decidedBy,
      LocalDateTime createdAt) {
    this.id = id;
    this.feedbackId = feedbackId;
    this.disposition = disposition;
    this.reason = reason;
    this.confirmationTarget = confirmationTarget;
    this.confirmationItems = confirmationItems;
    this.decidedBy = decidedBy;
    this.createdAt = createdAt;
  }

  /**
   * フィードバックの対応方針を決定する（UC-SR-009 基本フロー6〜9）。操作者の権限と、フィードバックが対象の Sprint Review に属する
   * ことの検証は呼び出し側で行う。
   *
   * @param id 対応方針の ID
   * @param feedbackId 対象のフィードバックの ID
   * @param disposition 対応方針
   * @param reason 判断理由
   * @param confirmationTarget 確認対象者（NEED_INFO のときだけ必須、それ以外は指定しない）
   * @param confirmationItems 確認事項（NEED_INFO のときだけ必須、それ以外は指定しない）
   * @param decidedBy 判断した従業員の ID
   * @param decidedAt 決定日時（作成日時になる）
   * @return 決定した対応方針
   * @throws IllegalArgumentException 判断理由が空白、NEED_INFO で確認項目が欠けている、NEED_INFO 以外で確認項目を指定した、
   *     または確認対象者が最大文字数を超える場合
   */
  public static ReviewFeedbackDisposition decide(
      SnowflakeId id,
      SnowflakeId feedbackId,
      ReviewFeedbackDispositionType disposition,
      String reason,
      @Nullable String confirmationTarget,
      @Nullable String confirmationItems,
      SnowflakeId decidedBy,
      LocalDateTime decidedAt) {
    validate(disposition, reason, confirmationTarget, confirmationItems);
    return new ReviewFeedbackDisposition(
        id,
        feedbackId,
        disposition,
        reason,
        confirmationTarget,
        confirmationItems,
        decidedBy,
        decidedAt);
  }

  /**
   * 対応方針を決め直す（設計判断D2）。ID・フィードバック・作成日時は変えず、更新日時を設定する。NEED_INFO 以外に決め直したときは、
   * 確認項目を指定できないため null になる。検証に失敗したときは何も変更しない。
   *
   * @param disposition 対応方針
   * @param reason 判断理由
   * @param confirmationTarget 確認対象者（NEED_INFO のときだけ必須、それ以外は指定しない）
   * @param confirmationItems 確認事項（NEED_INFO のときだけ必須、それ以外は指定しない）
   * @param decidedBy 決め直した従業員の ID
   * @param decidedAt 決め直した日時（更新日時になる）
   * @throws IllegalArgumentException {@link #decide} と同じ条件
   */
  public void redecide(
      ReviewFeedbackDispositionType disposition,
      String reason,
      @Nullable String confirmationTarget,
      @Nullable String confirmationItems,
      SnowflakeId decidedBy,
      LocalDateTime decidedAt) {
    validate(disposition, reason, confirmationTarget, confirmationItems);
    this.disposition = disposition;
    this.reason = reason;
    this.confirmationTarget = confirmationTarget;
    this.confirmationItems = confirmationItems;
    this.decidedBy = Objects.requireNonNull(decidedBy, "decidedBy");
    this.updatedAt = Objects.requireNonNull(decidedAt, "decidedAt");
  }

  private static void validate(
      ReviewFeedbackDispositionType disposition,
      String reason,
      @Nullable String confirmationTarget,
      @Nullable String confirmationItems) {
    Objects.requireNonNull(disposition, "disposition");
    if (reason.isBlank()) {
      throw new IllegalArgumentException("Disposition reason is required");
    }
    if (disposition == ReviewFeedbackDispositionType.NEED_INFO) {
      if (confirmationTarget == null || confirmationTarget.isBlank()) {
        throw new IllegalArgumentException("Confirmation target is required for NEED_INFO");
      }
      if (confirmationItems == null || confirmationItems.isBlank()) {
        throw new IllegalArgumentException("Confirmation items are required for NEED_INFO");
      }
      if (confirmationTarget.length() > CONFIRMATION_TARGET_MAX_LENGTH) {
        throw new IllegalArgumentException(
            "Confirmation target must be at most "
                + CONFIRMATION_TARGET_MAX_LENGTH
                + " characters");
      }
    } else if (confirmationTarget != null || confirmationItems != null) {
      throw new IllegalArgumentException(
          "Confirmation target and items can be specified only for NEED_INFO: " + disposition);
    }
  }
}
