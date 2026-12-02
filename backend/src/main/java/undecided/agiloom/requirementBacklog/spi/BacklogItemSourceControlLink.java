package undecided.agiloom.requirementBacklog.spi;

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
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログ項目に関連付けられたソース管理情報（UC-BL-025）。
 *
 * <p>コミット・ブランチ・PRを手動登録で関連付けます（Issue #828、案A）。ES-03（ソース管理システム）からの
 * 自動取得は #1131 で扱います。関連付け自体に INF-BL の採番はなく、バックログ項目（INF-BL-01）の
 * 付随情報として保持します。
 */
@Entity
@Table(schema = "undecided_ag", name = "backlog_item_source_control_links")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class BacklogItemSourceControlLink {

  /** 識別子（コミットハッシュ、ブランチ名、PR番号等）の最大長。 */
  public static final int IDENTIFIER_MAX_LENGTH = 255;

  /** URLの最大長。 */
  public static final int URL_MAX_LENGTH = 2000;

  /** タイトルの最大長。 */
  public static final int TITLE_MAX_LENGTH = 200;

  /** リンクの一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 関連付け先のバックログ項目ID。 */
  @Column(name = "backlog_item_id", nullable = false)
  protected SnowflakeId backlogItemId;

  /** ソース管理情報の種別（コミット／ブランチ／プルリクエスト）。 */
  @Enumerated(EnumType.STRING)
  @Column(name = "link_type", nullable = false)
  protected SourceControlLinkType linkType;

  /** 識別子（コミットハッシュ、ブランチ名、PR番号等）。 */
  @Column(name = "identifier", nullable = false)
  protected String identifier;

  /** ソース管理システム上のURL（任意）。 */
  @Column(name = "url")
  protected String url;

  /** 表示用タイトル（任意）。 */
  @Column(name = "title")
  protected String title;

  /** 関連付けた従業員ID。 */
  @Column(name = "linked_by", nullable = false)
  protected SnowflakeId linkedBy;

  /** 関連付け日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** 楽観ロック用バージョン列。 */
  @Version
  @Column(name = "version_col")
  protected Long versionCol;
}
