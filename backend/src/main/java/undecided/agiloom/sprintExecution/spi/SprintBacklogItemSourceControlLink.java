package undecided.agiloom.sprintExecution.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.BacklogItemSourceControlLink;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Backlog項目（INF-SP-03）に関連付けたソース管理情報（UC-SP-018）。
 *
 * <p>種別・識別子・タイトル・URL は ES-03（ソース管理システム）から取得した候補の値を保持する。
 * 長さの上限は ES-03 から取得する候補の上限（{@link BacklogItemSourceControlLink}）と同じ値とする。
 */
@Entity
@Table(
    schema = "undecided_ag",
    name = "sprint_backlog_item_source_control_links",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uq_sprint_backlog_item_source_control_links",
          columnNames = {"sprint_backlog_item_id", "link_type", "identifier"})
    })
@Getter
@Builder(access = AccessLevel.PRIVATE)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class SprintBacklogItemSourceControlLink {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected SprintBacklogItemSourceControlLink() {}

  /** 識別子（コミットSHA、ブランチ名、PR番号）の最大文字数。 */
  public static final int IDENTIFIER_MAX_LENGTH = BacklogItemSourceControlLink.IDENTIFIER_MAX_LENGTH;

  /** タイトルの最大文字数。 */
  public static final int TITLE_MAX_LENGTH = BacklogItemSourceControlLink.TITLE_MAX_LENGTH;

  /** URL の最大文字数。 */
  public static final int URL_MAX_LENGTH = BacklogItemSourceControlLink.URL_MAX_LENGTH;

  /** 種別（linkType）コード値の最大文字数。 */
  public static final int LINK_TYPE_MAX_LENGTH = 20;

  /** 関連付けの一意な識別子（Snowflake ID、アプリ側で採番）。 */
  @Id protected SnowflakeId id;

  /** 関連付け先の Sprint Backlog項目のID。 */
  @Column(name = "sprint_backlog_item_id", nullable = false)
  protected SnowflakeId sprintBacklogItemId;

  /** ソース管理情報の種別（コミット／ブランチ／プルリクエスト）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "link_type", nullable = false, length = LINK_TYPE_MAX_LENGTH)
  protected SourceControlLinkType linkType;

  /** 識別子（コミットSHA、ブランチ名、PR番号）。 */
  @Column(nullable = false, length = IDENTIFIER_MAX_LENGTH)
  protected String identifier;

  /** ES-03 から取得した表示用タイトル。 */
  @Column(length = TITLE_MAX_LENGTH)
  protected @Nullable String title;

  /** ES-03 上の URL。ブランチの場合は null。 */
  @Column(length = URL_MAX_LENGTH)
  protected @Nullable String url;

  /** 関連付けた従業員のID。 */
  @Column(name = "linked_by", nullable = false)
  protected SnowflakeId linkedBy;

  /** 楽観ロック用のバージョン。新規作成時は null（保存時に 0 が設定される）。 */
  @Version
  @Column(nullable = false)
  protected @Nullable Long version;

  /** 関連付けた日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /**
   * ソース管理情報の関連付けを新規作成する。
   *
   * @param id ID
   * @param sprintBacklogItemId 関連付け先の Sprint Backlog項目ID
   * @param linkType 種別
   * @param identifier 識別子
   * @param title ES-03 から取得したタイトル
   * @param url ES-03 上の URL
   * @param linkedBy 関連付けた従業員のID
   * @param createdAt 作成日時
   * @param updatedAt 更新日時
   * @return 新規作成した関連付け
   */
  public static SprintBacklogItemSourceControlLink create(
      @NonNull SnowflakeId id,
      @NonNull SnowflakeId sprintBacklogItemId,
      @NonNull SourceControlLinkType linkType,
      @NonNull String identifier,
      @Nullable String title,
      @Nullable String url,
      @NonNull SnowflakeId linkedBy,
      @NonNull LocalDateTime createdAt,
      @NonNull LocalDateTime updatedAt) {
    return SprintBacklogItemSourceControlLink.builder()
        .id(id)
        .sprintBacklogItemId(sprintBacklogItemId)
        .linkType(linkType)
        .identifier(identifier)
        .title(title)
        .url(url)
        .linkedBy(linkedBy)
        .createdAt(createdAt)
        .updatedAt(updatedAt)
        .build();
  }
}
