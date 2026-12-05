package undecided.association.relationshipMgmt.personRole.spi.employees;

import jakarta.persistence.Embeddable;
import com.github.mizo432.shared.common.precondition.ObjectPrecondition;
import com.github.mizo432.shared.common.precondition.StringPrecondition;
import com.github.mizo432.shared.common.primitive.Strings2;

@Embeddable
public class FullName {

  // JPA がリフレクションでフィールドを設定するため、引数なしコンストラクタでの初期化を静的には検証できない
  @SuppressWarnings("NullAway")
  protected FullName() {}

  /** 氏名(全角文字) */
  public static final String REGEX =
      "^[\u3000-\u303F\u3040-\u309F\u30A0-\u30FF\u4E00-\u9FFF\uFF01-\uFF5E]+$";

  public static final int MAX_LENGTH = 255;
  private String value;

  public FullName(String value) {
    this.value = value;
  }

  public static FullName of(String value) {
    ObjectPrecondition.checkNotNull(
        value, () -> new IllegalArgumentException("FullName cannot be null"));
    StringPrecondition.checkMaxLength(
        value,
        MAX_LENGTH,
        () -> new IllegalArgumentException("FullName cannot exceed 255 characters"));
    StringPrecondition.checkRegex(
        value,
        REGEX,
        () -> new IllegalArgumentException("FullName must match the pattern " + REGEX));
    return new FullName(value);
  }

  public String getValue() {
    return value;
  }

  @Override
  public String toString() {
    return Strings2.toString(value);
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    FullName that = (FullName) o;
    return java.util.Objects.equals(value, that.value);
  }

  @Override
  public int hashCode() {
    return java.util.Objects.hash(value);
  }
}
