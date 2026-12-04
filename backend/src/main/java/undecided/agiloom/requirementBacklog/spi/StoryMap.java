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
 * Story Mapエンティティ（INF-BL-13 Story Map）。
 *
 * <p>ユーザーストーリーマップの基本情報を表します（UC-BL-023）。
 * 1つのStory Mapは1つのProductに属します（BR-USM-01）。権限判定と配置Storyの所属は
 * スクラムチーム単位で行うため、scrumTeamIdも保持します。productIdはモジュール内に
 * Productの射影がないため、作成時に受け取って保持します。
 *
 * <p>バージョン番号（mapVersion）と系列ID（seriesId）によるバージョン管理は
 * 第4段（#1127）で扱います。
 *
 * <p>インスタンスは {@code @Builder} を使用して作成します。
 */
@Entity
@Table(schema = "undecided_ag", name = "story_maps")
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class StoryMap {
  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected StoryMap() {}

  /** マップ名の最大長。 */
  public static final int MAP_NAME_MAX_LENGTH = 200;

  /** 説明の最大長。 */
  public static final int DESCRIPTION_MAX_LENGTH = 2000;

  /** Story Mapの一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 所属するスクラムチームのID。他領域のエンティティは参照せず、IDのみを保持する。 */
  @Column(name = "scrum_team_id", nullable = false)
  protected SnowflakeId scrumTeamId;

  /** 対象プロダクトのID。他領域のエンティティは参照せず、IDのみを保持する。 */
  @Column(name = "product_id", nullable = false)
  protected SnowflakeId productId;

  /** バージョン系列の識別子。複製されたマップは同じ系列IDを持ちます（第4段 #1127）。 */
  @Column(name = "series_id", nullable = false)
  protected SnowflakeId seriesId;

  /** マップ名（必須、最大200文字）。 */
  @Column(name = "map_name", nullable = false, length = MAP_NAME_MAX_LENGTH)
  protected String mapName;

  /** マップの目的や対象業務（任意、最大2000文字）。 */
  @Column(columnDefinition = "TEXT")
  protected @Nullable String description;

  /** 作成者の従業員ID。 */
  @Column(name = "creator_employee_id", nullable = false)
  protected SnowflakeId creatorEmployeeId;

  /** 状態（DRAFT／IN_PROGRESS／PUBLISHED）。 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  protected StoryMapStatus status;

  /** バージョン番号（任意）。 */
  @Column(name = "map_version", length = 50)
  protected @Nullable String mapVersion;

  /** 作成日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /** 最終更新者の従業員ID。 */
  @Column(name = "updated_by_employee_id")
  protected @Nullable SnowflakeId updatedByEmployeeId;

  /** 楽観ロック用のバージョン番号。JPAが管理するフィールドであり、ビルダーでは設定しない。 */
  @Version
  @Column(name = "version")
  protected @Nullable Integer version;

  /**
   * Story Mapをビルダーパターンで構築します。
   *
   * <p>ビルダーの {@code build()} 時に {@code createdAt}・{@code updatedAt} が未設定の場合は例外をスローします。
   */
  @Builder(builderMethodName = "builder")
  private static StoryMap build(
      SnowflakeId id,
      SnowflakeId scrumTeamId,
      SnowflakeId productId,
      @Nullable SnowflakeId seriesId,
      String mapName,
      @Nullable String description,
      SnowflakeId creatorEmployeeId,
      StoryMapStatus status,
      @Nullable String mapVersion,
      LocalDateTime createdAt,
      LocalDateTime updatedAt,
      @Nullable SnowflakeId updatedByEmployeeId) {
    StoryMap storyMap = new StoryMap();
    storyMap.id = id;
    storyMap.scrumTeamId = scrumTeamId;
    storyMap.productId = productId;
    storyMap.seriesId = seriesId != null ? seriesId : id;
    storyMap.mapName = mapName;
    storyMap.description = description;
    storyMap.creatorEmployeeId = creatorEmployeeId;
    storyMap.status = status;
    storyMap.mapVersion = mapVersion;
    storyMap.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    storyMap.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    storyMap.updatedByEmployeeId = updatedByEmployeeId;
    return storyMap;
  }

  /** マップ名・説明・状態を更新します。 */
  public void update(
      @NonNull String mapName,
      @Nullable String description,
      @NonNull StoryMapStatus status,
      @NonNull SnowflakeId updatedByEmployeeId,
      @NonNull LocalDateTime now) {
    this.mapName = mapName;
    this.description = description;
    this.status = status;
    this.updatedByEmployeeId = updatedByEmployeeId;
    this.updatedAt = now;
  }

  /** マップを公開します。バージョン番号が未設定の場合は「1」を設定します（第4段 #1127）。 */
  public void publish(@NonNull SnowflakeId updatedByEmployeeId, @NonNull LocalDateTime now) {
    this.status = StoryMapStatus.PUBLISHED;
    if (this.mapVersion == null) {
      this.mapVersion = "1";
    }
    this.updatedByEmployeeId = updatedByEmployeeId;
    this.updatedAt = now;
  }

  /** 最終更新情報を記録します（配下の変更時に使用）。 */
  public void touch(@NonNull SnowflakeId updatedByEmployeeId, @NonNull LocalDateTime now) {
    this.updatedByEmployeeId = updatedByEmployeeId;
    this.updatedAt = now;
  }
}
