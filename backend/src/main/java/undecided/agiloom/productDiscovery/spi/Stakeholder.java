package undecided.agiloom.productDiscovery.spi;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * ステークホルダーエンティティ（INF-DIS-06）。
 *
 * <p>プロダクトの関係者と、その関心事・影響範囲・連絡方法を記録します。桁数は 2_RDRASpec の項目辞書（2.9 stakeholder）に、
 * 連絡方法の必須性は UC-DIS-014 の制約 1 に従います。影響範囲・連絡方法はカテゴリー（ADR-004）のコード値を保持し、
 * 処理の分岐には使用しません。
 */
@Entity
@Table(schema = "undecided_ag", name = "stakeholders")
@Getter
@Builder
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Stakeholder {

  /** 名前の最大文字数（項目辞書 2.9）。 */
  public static final int NAME_MAX_LENGTH = 100;

  /** 組織の最大文字数（項目辞書 2.9）。 */
  public static final int ORGANIZATION_MAX_LENGTH = 100;

  /** 関心事の最大文字数（項目辞書 2.9）。 */
  public static final int INTEREST_MAX_LENGTH = 200;

  /** 影響範囲・連絡方法（カテゴリーコード）の最大文字数（項目辞書 2.9）。 */
  public static final int CATEGORY_CODE_MAX_LENGTH = 50;

  /** カテゴリーコードの文字セット（項目辞書 1.1 CS-CODE）。 */
  public static final Pattern CATEGORY_CODE_PATTERN = Pattern.compile("^[A-Z_]+$");

  /** ステークホルダーの一意な識別子。 */
  @Id protected SnowflakeId id;

  /** 名前。 */
  @Column(nullable = false, length = NAME_MAX_LENGTH)
  protected String name;

  /** 所属組織。 */
  @Column(length = ORGANIZATION_MAX_LENGTH)
  @Nullable protected String organization;

  /** 関心事。 */
  @Column(length = INTEREST_MAX_LENGTH)
  @Nullable protected String interest;

  /** 影響範囲（カテゴリーコード）。 */
  @Column(name = "impact_scope", length = CATEGORY_CODE_MAX_LENGTH)
  @Nullable protected String impactScope;

  /** 連絡方法（カテゴリーコード）。 */
  @Column(name = "contact_method", nullable = false, length = CATEGORY_CODE_MAX_LENGTH)
  protected String contactMethod;

  /** 登録日時。 */
  @Column(name = "registered_at", nullable = false, updatable = false)
  protected LocalDateTime registeredAt;

  /** 最終更新日時。 */
  @Column(name = "updated_at", nullable = false)
  protected LocalDateTime updatedAt;

  /**
   * ステークホルダーの全項目を更新します（UC-DIS-015）。登録日時は変更しません。入力の検証は呼び出し側で行います。
   *
   * @param name 名前
   * @param organization 所属組織
   * @param interest 関心事
   * @param impactScope 影響範囲（カテゴリーコード）
   * @param contactMethod 連絡方法（カテゴリーコード）
   * @param updatedAt 更新日時
   */
  public void update(
      String name,
      @Nullable String organization,
      @Nullable String interest,
      @Nullable String impactScope,
      String contactMethod,
      LocalDateTime updatedAt) {
    this.name = name;
    this.organization = organization;
    this.interest = interest;
    this.impactScope = impactScope;
    this.contactMethod = contactMethod;
    this.updatedAt = updatedAt;
  }
}
