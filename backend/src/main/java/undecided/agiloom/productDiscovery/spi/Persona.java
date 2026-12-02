package undecided.agiloom.productDiscovery.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Personaエンティティ（INF-DIS-07）。
 *
 * <p>ユーザー像、ニーズ、利用状況を定義するペルソナを管理します。 ペルソナはプロダクトやチームに紐付かないグローバルなマスタです。
 */
@Entity
@Table(schema = "undecided_ag", name = "personas")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Persona {

  /** ペルソナ名の最大文字数。 */
  public static final int NAME_MAX_LENGTH = 255;

  /** ユーザー像の最大文字数。 */
  public static final int USER_PROFILE_MAX_LENGTH = 1000;

  /** ニーズの最大文字数。 */
  public static final int NEEDS_MAX_LENGTH = 2000;

  /** 利用状況の最大文字数。 */
  public static final int USAGE_CONTEXT_MAX_LENGTH = 1000;

  /** 前提の最大文字数。 */
  public static final int ASSUMPTIONS_MAX_LENGTH = 1000;

  /** 根拠の最大文字数。 */
  public static final int RATIONALE_MAX_LENGTH = 1000;

  /** ペルソナの一意な識別子。 */
  @Id protected SnowflakeId id;

  /** ペルソナの名前。 */
  @Column(nullable = false, length = NAME_MAX_LENGTH)
  protected String name;

  /** ユーザー像。 */
  @Column(name = "user_profile", nullable = false, columnDefinition = "TEXT")
  protected String userProfile;

  /** ユーザーのニーズ。 */
  @Column(columnDefinition = "TEXT")
  protected String needs;

  /** 利用状況。 */
  @Column(name = "usage_context", columnDefinition = "TEXT")
  protected String usageContext;

  /** 前提条件。 */
  @Column(columnDefinition = "TEXT")
  protected String assumptions;

  /** ペルソナ作成の根拠。 */
  @Column(columnDefinition = "TEXT")
  protected String rationale;

  /** ペルソナが作成された日時。 */
  @Column(name = "created_at", nullable = false, updatable = false)
  protected LocalDateTime createdAt;

  /** ペルソナが最後に更新された日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;
}
