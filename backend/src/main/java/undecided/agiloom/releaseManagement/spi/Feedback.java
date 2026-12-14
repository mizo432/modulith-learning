package undecided.agiloom.releaseManagement.spi;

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
 * フィードバック（INF-AD-07）。収集の規則は {@link #collect} に書く。
 *
 * <p>1 つのリリース計画（INF-AD-01）に複数のフィードバックが関連付く（多対1）。初期状態は新規（docs/plans/issue-788-plan.md F4）。
 * UC の「評価」は重要度として持ち（F3）、分類・重要度は任意のカテゴリーのコード値とする（ADR-004、F5）。作成日時はサーバーが登録
 * ごとに付けるため、同一性（利用者名・内容・作成日時）のための一意制約は持たない（F8）。項目の最大文字数は定数を正とし、検証・
 * 列定義・テストはこの定数を参照する（ADR-002）。requirementBacklog のフィードバック（エンティティ名 Feedback、テーブル feedbacks）
 * とは別の情報のため、エンティティ名とテーブル名を分ける（F6）。
 */
@Entity(name = "ReleaseFeedback")
@Table(schema = "undecided_ag", name = "release_feedbacks")
@Getter
public class Feedback {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected Feedback() {}

  /** 利用者名の最大文字数（資料に定めがないため EVT-AD-010 の制約に合わせる、docs/plans/issue-788-plan.md F2）。 */
  public static final int USER_NAME_MAX_LENGTH = 255;

  /** フィードバック内容の最大文字数（UC-AD-015 制約2）。 */
  public static final int CONTENT_MAX_LENGTH = 2000;

  /** 分類（カテゴリーのコード値）の最大文字数（AG-01 のカテゴリーコードの先例に合わせる、F5）。 */
  public static final int CATEGORY_MAX_LENGTH = 50;

  /** 重要度（カテゴリーのコード値）の最大文字数（AG-01 のカテゴリーコードの先例に合わせる、F5）。 */
  public static final int IMPORTANCE_MAX_LENGTH = 50;

  /**
   * 分類・重要度の入力形式。英大文字とアンダースコアだけのコード値か、未入力として扱う空文字・空白だけ（ADR-004、F5）。
   */
  public static final String OPTIONAL_CODE_PATTERN = ReleaseTextRules.OPTIONAL_CATEGORY_CODE_PATTERN;

  /** 状態（status）コード値の最大文字数。 */
  public static final int STATUS_MAX_LENGTH = 20;

  /** フィードバックの一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 関連付けたリリース計画の ID。 */
  @Column(name = "release_plan_id", nullable = false, updatable = false)
  protected SnowflakeId releasePlanId;

  /** 利用者名（必須、INF-AD-07）。 */
  @Column(name = "user_name", nullable = false, updatable = false, length = USER_NAME_MAX_LENGTH)
  protected String userName;

  /** フィードバック内容（必須、UC-AD-015 制約1・制約2）。 */
  @Column(nullable = false, updatable = false, length = CONTENT_MAX_LENGTH)
  protected String content;

  /** 分類（任意。カテゴリーのコード値。未入力なら null）。 */
  @Column(updatable = false, length = CATEGORY_MAX_LENGTH)
  protected @Nullable String category;

  /** 重要度（任意。UC の「評価」。カテゴリーのコード値。未入力なら null）。 */
  @Column(updatable = false, length = IMPORTANCE_MAX_LENGTH)
  protected @Nullable String importance;

  /** 状態。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = STATUS_MAX_LENGTH)
  protected FeedbackStatus status;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  private Feedback(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String userName,
      String content,
      @Nullable String category,
      @Nullable String importance,
      LocalDateTime createdAt) {
    this.id = id;
    this.releasePlanId = releasePlanId;
    this.userName = userName;
    this.content = content;
    this.category = category;
    this.importance = importance;
    this.status = FeedbackStatus.NEW;
    this.createdAt = createdAt;
    this.updatedAt = createdAt;
  }

  /**
   * フィードバックを収集する（UC-AD-015 基本フロー3〜5）。新規（初期状態）で作り、更新日時は作成日時になる。分類・重要度が
   * 空白だけなら未入力として扱う。対象のリリース計画の存在は呼び出し側で確かめる。
   *
   * @param id フィードバックの ID
   * @param releasePlanId 関連付けるリリース計画の ID
   * @param userName 利用者名
   * @param content フィードバック内容
   * @param category 分類（任意。null または空白なら未入力）
   * @param importance 重要度（任意。null または空白なら未入力）
   * @param createdAt 作成日時
   * @return 新規のフィードバック
   * @throws NullPointerException 分類・重要度以外の引数のいずれかが null の場合
   * @throws IllegalArgumentException 必須の文字列項目が空白の場合、文字列項目が最大文字数を超える場合、または分類・重要度が
   *     コード値の形式でない場合
   */
  public static Feedback collect(
      SnowflakeId id,
      SnowflakeId releasePlanId,
      String userName,
      String content,
      @Nullable String category,
      @Nullable String importance,
      LocalDateTime createdAt) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(releasePlanId, "releasePlanId");
    Objects.requireNonNull(userName, "userName");
    Objects.requireNonNull(content, "content");
    Objects.requireNonNull(createdAt, "createdAt");
    ReleaseTextRules.requireText(userName, "User name", USER_NAME_MAX_LENGTH);
    ReleaseTextRules.requireText(content, "Content", CONTENT_MAX_LENGTH);
    String normalizedCategory =
        ReleaseTextRules.normalizeOptionalCategoryCode(category, "Category", CATEGORY_MAX_LENGTH);
    String normalizedImportance =
        ReleaseTextRules.normalizeOptionalCategoryCode(
            importance, "Importance", IMPORTANCE_MAX_LENGTH);

    return new Feedback(
        id,
        releasePlanId,
        userName,
        content,
        normalizedCategory,
        normalizedImportance,
        createdAt);
  }
}
