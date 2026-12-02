package undecided.agiloom.requirementBacklog.spi;

import com.github.mizo432.shared.converter.EncryptedStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * スクラムチーム単位のソース管理リポジトリ設定（UC-BL-025、Issue #1131、案A）。
 *
 * <p>ES-03（ソース管理システム。現時点では GitHub）からコミット・ブランチ・PR を自動取得するための接続設定です。
 * アクセストークンは {@link EncryptedStringConverter} で暗号化して保存します。
 */
@Entity
@Table(schema = "undecided_ag", name = "source_control_repository_settings")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class SourceControlRepositorySetting {

  /** リポジトリのオーナー（GitHub のユーザー名または Organization 名）の最大長。 */
  public static final int OWNER_MAX_LENGTH = 100;

  /** リポジトリ名の最大長。 */
  public static final int REPOSITORY_MAX_LENGTH = 100;

  /** アクセストークン（平文）の最大長。 */
  public static final int TOKEN_MAX_LENGTH = 512;

  /** 設定の一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 対象のスクラムチームID。チームごとに1件だけ設定できます。 */
  @Column(name = "scrum_team_id", nullable = false)
  protected SnowflakeId scrumTeamId;

  /** リポジトリのオーナー。 */
  @Column(name = "owner", nullable = false)
  protected String owner;

  /** リポジトリ名。 */
  @Column(name = "repository", nullable = false)
  protected String repository;

  /** アクセストークン。暗号化して保存され、未設定の場合は null です。 */
  @Convert(converter = EncryptedStringConverter.class)
  @Column(name = "access_token")
  protected @Nullable String accessToken;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** 楽観ロック用バージョン列。 */
  @Version
  @Column(name = "version_col")
  protected Long versionCol;

  /**
   * 設定を更新します。アクセストークンに null を渡した場合は既存のトークンを保持します。
   *
   * @param owner 新しいオーナー
   * @param repository 新しいリポジトリ名
   * @param accessToken 新しいアクセストークン。null の場合は変更しません
   * @param now 更新日時
   */
  public void update(
      String owner, String repository, @Nullable String accessToken, LocalDateTime now) {
    this.owner = owner;
    this.repository = repository;
    if (accessToken != null) {
      this.accessToken = accessToken;
    }
    this.updatedAt = now;
  }

  /** アクセストークンが設定されているかどうかを返します。 */
  public boolean hasAccessToken() {
    return accessToken != null && !accessToken.isBlank();
  }
}
