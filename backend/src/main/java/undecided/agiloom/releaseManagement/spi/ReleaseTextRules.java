package undecided.agiloom.releaseManagement.spi;

import org.jspecify.annotations.Nullable;

/** リリース管理の文字列項目に共通する入力規則（必須項目の空白・最大文字数、任意項目の正規化、カテゴリーのコード値の形式）。 */
final class ReleaseTextRules {

  private static final String CATEGORY_CODE = "[A-Z_]+";

  /** カテゴリーのコード値（ADR-004）の形式。英大文字とアンダースコアだけ。 */
  static final String CATEGORY_CODE_PATTERN = "^" + CATEGORY_CODE + "$";

  /**
   * 任意のカテゴリーのコード値の入力形式。コード値に加え、未入力として扱う空文字・空白だけ（{@link String#isBlank} と同じ空白の定義）
   * を許す。
   */
  static final String OPTIONAL_CATEGORY_CODE_PATTERN =
      "^(" + CATEGORY_CODE + "|\\p{javaWhitespace}*)$";

  private ReleaseTextRules() {}

  /**
   * カテゴリーのコード値の形式を検証する（ADR-004）。
   *
   * @throws IllegalArgumentException 英大文字とアンダースコア以外を含む場合
   */
  static void requireCategoryCode(String value, String label) {
    if (!value.matches(CATEGORY_CODE_PATTERN)) {
      throw new IllegalArgumentException(
          label + " must consist of uppercase letters and underscores");
    }
  }

  /**
   * 必須の文字列項目を検証する。
   *
   * @throws IllegalArgumentException 空白だけの場合、または最大文字数を超える場合
   */
  static void requireText(String value, String label, int maxLength) {
    if (value.isBlank()) {
      throw new IllegalArgumentException(label + " is required");
    }
    if (value.length() > maxLength) {
      throw new IllegalArgumentException(label + " must be at most " + maxLength + " characters");
    }
  }

  /**
   * 任意の文字列項目を正規化する。null または空白だけなら未入力として null を返す。
   *
   * @throws IllegalArgumentException 最大文字数を超える場合
   */
  static @Nullable String normalizeOptionalText(
      @Nullable String value, String label, int maxLength) {
    String normalized = value == null || value.isBlank() ? null : value;
    if (normalized != null && normalized.length() > maxLength) {
      throw new IllegalArgumentException(label + " must be at most " + maxLength + " characters");
    }
    return normalized;
  }

  /**
   * 任意のカテゴリーのコード値を正規化する。null または空白だけなら未入力として null を返す。
   *
   * @throws IllegalArgumentException 最大文字数を超える場合、または英大文字とアンダースコア以外を含む場合
   */
  static @Nullable String normalizeOptionalCategoryCode(
      @Nullable String value, String label, int maxLength) {
    String normalized = normalizeOptionalText(value, label, maxLength);
    if (normalized != null) {
      requireCategoryCode(normalized, label);
    }
    return normalized;
  }
}
