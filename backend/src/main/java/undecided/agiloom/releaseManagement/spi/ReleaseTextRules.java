package undecided.agiloom.releaseManagement.spi;

import org.jspecify.annotations.Nullable;

/** リリース管理の文字列項目に共通する入力規則（必須項目の空白・最大文字数、任意項目の正規化）。 */
final class ReleaseTextRules {

  private ReleaseTextRules() {}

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
}
