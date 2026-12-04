package undecided.association.relationshipMgmt.spi.party.orgUnit;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import lombok.EqualsAndHashCode;
import org.jspecify.annotations.Nullable;
import com.github.mizo432.shared.common.primitive.Strings2;
import com.github.mizo432.shared.value.StringCode;

/**
 * 組織単位の状態を表す値オブジェクトクラス。
 *
 * <p>このクラスは、組織単位の有効・無効などの状態を識別するためのコードを管理します。
 *
 * <p>組織単位の状態は文字列として格納され、組織単位のライフサイクル管理において使用されます。
 * 状態コードは英大文字とアンダースコアで構成され、文字数は1文字以上20文字以下である必要があります。
 *
 * <p>用途:
 *
 * <p>組織単位の有効・無効状態を管理するために使用され、アクティブな組織単位のフィルタリングなどで利用されます。
 */
@EqualsAndHashCode
public class OrgUnitStatus implements StringCode<OrgUnitStatus> {

  /** 状態コードの最小文字数。 */
  public static final int MIN_LENGTH = 1;

  /** 状態コードの最大文字数。 */
  public static final int MAX_LENGTH = 20;

  /** 状態コードの正規表現（英大文字とアンダースコアのみ）。 */
  public static final String REGEX = "^[A-Z_]+$";

  /** 有効状態。 */
  public static final OrgUnitStatus ACTIVE = new OrgUnitStatus("ACTIVE");

  /** 無効状態。 */
  public static final OrgUnitStatus INACTIVE = new OrgUnitStatus("INACTIVE");

  private final @Nullable String value;

  protected OrgUnitStatus() {
    value = null;
  }

  private OrgUnitStatus(String value) {
    this.value = value;
  }

  /**
   * 文字列から組織単位の状態を作成します。
   *
   * @param status 状態コード（英大文字とアンダースコアのみ、1文字以上20文字以下）
   * @return 組織単位の状態の値オブジェクト
   * @throws IllegalArgumentException 状態コードがnull、空、文字数制限を超えている、または英大文字とアンダースコアのみで構成されていない場合
   */
  public static OrgUnitStatus of(String status) {
    if (status == null) {
      throw new IllegalArgumentException("status must not be null");
    }
    String trimmed = status.trim();
    if (trimmed.isEmpty()) {
      throw new IllegalArgumentException("status must not be empty");
    }
    if (trimmed.length() < MIN_LENGTH || trimmed.length() > MAX_LENGTH) {
      throw new IllegalArgumentException(
          "status must be between "
              + MIN_LENGTH
              + " and "
              + MAX_LENGTH
              + " characters, but was: "
              + trimmed);
    }
    if (!trimmed.matches(REGEX)) {
      throw new IllegalArgumentException(
          "status must contain only uppercase letters and underscores, but was: " + trimmed);
    }
    return new OrgUnitStatus(trimmed);
  }

  /**
   * 空の組織単位の状態を表すインスタンスを返します。
   *
   * @return 空の {@link OrgUnitStatus} インスタンス
   */
  public static OrgUnitStatus empty() {
    return new OrgUnitStatus();
  }

  /**
   * 組織単位の状態の値を返します。
   *
   * @return 組織単位の状態の文字列
   */
  @Override
  public @Nullable String value() {
    return value;
  }

  /**
   * 組織単位の状態が空かどうかを判定します。
   *
   * @return 組織単位の状態が空である場合は {@code true} を返し、そうでない場合は {@code false} を返します。
   */
  @Override
  public boolean isEmpty() {
    return Strings2.isEmpty(value);
  }

  /**
   * 組織単位の状態の文字列表現を返します。
   *
   * @return 組織単位の状態の文字列
   */
  @Override
  public String toString() {
    return Strings2.toString(value);
  }

  /** OrgUnitStatusとデータベースの文字列を相互に変換するためのJPAコンバーターです。 */
  @Converter(autoApply = true)
  public static class OrgUnitStatusConverter implements AttributeConverter<OrgUnitStatus, String> {

    /**
     * エンティティ属性をデータベースカラムに変換します。
     *
     * @param attribute 変換対象の {@code OrgUnitStatus} 属性
     * @return データベースに保存する {@code String}。属性が {@code null} の場合は {@code null}
     */
    @Override
    public @Nullable String convertToDatabaseColumn(@Nullable OrgUnitStatus attribute) {
      return attribute != null ? attribute.value() : null;
    }

    /**
     * データベースカラムをエンティティ属性に変換します。
     *
     * @param dbData データベースから読み込んだ {@code String}。{@code null} の可能性があります。
     * @return 変換された {@code OrgUnitStatus} インスタンス。データベースデータが {@code null} の場合は空のインスタンス
     */
    @Override
    public OrgUnitStatus convertToEntityAttribute(@Nullable String dbData) {
      if (dbData == null) {
        return OrgUnitStatus.empty();
      }
      return new OrgUnitStatus(dbData);
    }
  }
}
