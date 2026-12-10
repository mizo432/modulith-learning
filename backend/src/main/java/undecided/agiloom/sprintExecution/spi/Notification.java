package undecided.agiloom.sprintExecution.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 通知エンティティ。
 *
 * <p>ユーザーへの通知を管理します。Sprintの進捗状況やタスクの割り当てなど、
 * チームメンバーへの重要な情報を通知するために使用されます。
 *
 * <p>C7修正により{@code @Data}は{@code @Getter}に置き換えられ、{@code create()}ファクトリメソッドを使用して
 * インスタンスを作成します。{@code @Builder}は既存のコードとの互換性のために維持されています。
 */
@Entity
@Table(schema = "undecided_ag", name = "notifications")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Notification {

  /** 通知のタイトル（title）の最大文字数。 */
  public static final int TITLE_MAX_LENGTH = 200;

  /** 通知の内容（content）の最大文字数。 */
  public static final int CONTENT_MAX_LENGTH = 2000;

  /** 通知種別（type）コード値の最大文字数。 */
  public static final int TYPE_MAX_LENGTH = 20;

  /** 通知の一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id
  protected SnowflakeId id;

  /** 通知を受信するユーザーのID。 */
  @Column(name = "recipient_id", nullable = false)
  protected SnowflakeId recipientId;

  /** 通知に関連する製品のID。 */
  @Column(name = "product_id", nullable = false)
  protected SnowflakeId productId;

  /** 通知のタイトル。 */
  @Column(nullable = false, length = TITLE_MAX_LENGTH)
  protected String title;

  /** 通知の詳細な内容。列は物理モデルどおり TEXT とし、最大文字数は {@link #CONTENT_MAX_LENGTH} で検証する。 */
  @Column(nullable = false, columnDefinition = "TEXT")
  protected String content;

  /** 通知の種類（TASK_ASSIGNED, SPRINT_STARTED, DEADLINE_APPROACHINGなど）。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = TYPE_MAX_LENGTH)
  protected NotificationType type;

  /** 既読フラグ。trueの場合は通知が読み取られたことを示します。 */
  @Column(name = "is_read", nullable = false)
  @Builder.Default
  protected Boolean isRead = false;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  /** 通知が作成された日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 通知が最後に更新された日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** 通知が論理削除された日時。nullの場合は未削除です。 */
  @Column(name = "deleted_at")
  protected @Nullable LocalDateTime deletedAt;

    /**
     * 通知を新規作成します。
     *
     * @param id ID
     * @param recipientId 受信者ID
     * @param productId 製品ID
     * @param title タイトル
     * @param content 内容
     * @param type 通知種別
     * @param isRead 既読フラグ
     * @param createdAt 作成日時
     * @param updatedAt 更新日時
     * @param deletedAt 削除日時
     * @return 新規作成されたNotificationインスタンス
     */
    public static Notification create(
            @NonNull SnowflakeId id,
            @NonNull SnowflakeId recipientId,
            @NonNull SnowflakeId productId,
            @NonNull String title,
            @NonNull String content,
            @NonNull NotificationType type,
            Boolean isRead,
            @NonNull LocalDateTime createdAt,
            @NonNull LocalDateTime updatedAt,
            @Nullable LocalDateTime deletedAt) {
        return Notification.builder()
                .id(id)
                .recipientId(recipientId)
                .productId(productId)
                .title(title)
                .content(content)
                .type(type)
                .isRead(isRead)
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .deletedAt(deletedAt)
                .build();
    }

    public void markAsRead(@NonNull LocalDateTime now) {
        this.isRead = true;
        this.updatedAt = now;
    }
}
