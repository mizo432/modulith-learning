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
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 未決定事項エンティティ（INF-BL-25 未決定一覧）。
 *
 * <p>スクラムチームが管理する未決定事項を表します。タイトルとカテゴリが必須で（BR-BL-06）、
 * 登録時は「未決定」状態になります。状態遷移は未決定 → 決定済み／却下 のみ許可されます（COND-BL-10）。
 *
 * <p>インスタンスは {@code @Builder} を使用して作成します。
 */
@Entity
@Table(schema = "undecided_ag", name = "undecided_items")
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class UndecidedItem {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected UndecidedItem() {}

  /** タイトルの最大長。 */
  public static final int TITLE_MAX_LENGTH = 200;

  /** 未決定事項の一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 所属するスクラムチームのID。他領域のエンティティは参照せず、IDのみを保持する。 */
  @Column(name = "scrum_team_id", nullable = false)
  protected SnowflakeId scrumTeamId;

  /** タイトル（必須、最大200文字）。 */
  @Column(nullable = false, length = TITLE_MAX_LENGTH)
  protected String title;

  /** カテゴリ（必須）。DBにはコード値のみを保持する（ADR-003）。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  protected UndecidedItemCategory category;

  /** 詳細（任意、TEXT型で上限なし）。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String details;

  /** 状態（区分値）。DBにはコード値のみを保持する（ADR-003）。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  protected UndecidedItemStatus status;

  /** 決定内容（決定済みの場合に記録、TEXT型）。 */
  @Column(name = "decision_content", columnDefinition = "TEXT")
  protected @Nullable String decisionContent;

  /** 却下理由（却下の場合に記録、TEXT型）。 */
  @Column(name = "rejection_reason", columnDefinition = "TEXT")
  protected @Nullable String rejectionReason;

  /** 登録した従業員のID。 */
  @Column(name = "creator_employee_id", nullable = false)
  protected SnowflakeId creatorEmployeeId;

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
   * 未決定事項をビルダーパターンで構築します。
   *
   * <p>ビルダーの {@code build()} 時に {@code status} が未設定の場合は {@link UndecidedItemStatus#UNDECIDED} を、
   * {@code createdAt}・{@code updatedAt} が未設定の場合は例外をスローします。
   */
  @Builder(builderMethodName = "builder")
  private static UndecidedItem build(
      SnowflakeId id,
      SnowflakeId scrumTeamId,
      String title,
      UndecidedItemCategory category,
      @Nullable String details,
      UndecidedItemStatus status,
      @Nullable String decisionContent,
      @Nullable String rejectionReason,
      SnowflakeId creatorEmployeeId,
      LocalDateTime createdAt,
      LocalDateTime updatedAt) {
    UndecidedItem item = new UndecidedItem();
    item.id = id;
    item.scrumTeamId = scrumTeamId;
    item.title = title;
    item.category = category;
    item.details = details;
    item.status = status != null ? status : UndecidedItemStatus.UNDECIDED;
    item.decisionContent = decisionContent;
    item.rejectionReason = rejectionReason;
    item.creatorEmployeeId = creatorEmployeeId;
    item.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    item.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    return item;
  }

  /**
   * 未決定事項を「決定済み」に変更し、決定内容を記録します（UC-BL-034）。
   *
   * @param decisionContent 決定内容（必須）
   * @param now 更新日時
   * @throws IllegalStateException 現在の状態が「未決定」でない場合
   * @throws IllegalArgumentException 決定内容が空の場合
   */
  public void decide(@NonNull String decisionContent, @NonNull LocalDateTime now) {
    if (this.status != UndecidedItemStatus.UNDECIDED) {
      throw new IllegalStateException(
          "Invalid status transition: " + this.status + " -> " + UndecidedItemStatus.DECIDED);
    }
    if (decisionContent.isBlank()) {
      throw new IllegalArgumentException("Decision content must not be empty");
    }
    this.status = UndecidedItemStatus.DECIDED;
    this.decisionContent = decisionContent;
    this.updatedAt = now;
  }

  /**
   * 未決定事項を「却下」に変更し、却下理由を記録します（UC-BL-034）。
   *
   * @param rejectionReason 却下理由（必須）
   * @param now 更新日時
   * @throws IllegalStateException 現在の状態が「未決定」でない場合
   * @throws IllegalArgumentException 却下理由が空の場合
   */
  public void reject(@NonNull String rejectionReason, @NonNull LocalDateTime now) {
    if (this.status != UndecidedItemStatus.UNDECIDED) {
      throw new IllegalStateException(
          "Invalid status transition: " + this.status + " -> " + UndecidedItemStatus.REJECTED);
    }
    if (rejectionReason.isBlank()) {
      throw new IllegalArgumentException("Rejection reason must not be empty");
    }
    this.status = UndecidedItemStatus.REJECTED;
    this.rejectionReason = rejectionReason;
    this.updatedAt = now;
  }
}
