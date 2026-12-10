package undecided.agiloom.productDiscovery.internal.command;

import org.jspecify.annotations.Nullable;

/** コマンドサービス共通の入力チェック・正規化ヘルパです。 */
final class CommandPreconditions {

  private CommandPreconditions() {}

  /**
   * 文字列が最大文字数以内であることを検証します。
   *
   * @throws IllegalArgumentException 最大文字数を超える場合
   */
  static void checkMaxLength(String value, int maxLength, String fieldName) {
    if (value.length() > maxLength) {
      throw new IllegalArgumentException(
          fieldName + " must be at most " + maxLength + " characters");
    }
  }

  /** null・空文字・空白のみの文字列を null に正規化します。 */
  static @Nullable String blankToNull(@Nullable String value) {
    return value == null || value.isBlank() ? null : value;
  }

  /**
   * 長さ上限のない必須のテキスト項目（TEXT）を検証して返します。空白のみは未入力として扱います。
   *
   * @throws IllegalArgumentException 未入力・空白のみの場合
   */
  static String checkRequiredText(@Nullable String value, String fieldName) {
    String normalized = blankToNull(value);
    if (normalized == null) {
      throw new IllegalArgumentException(fieldName + " must not be blank");
    }
    return normalized;
  }

  /**
   * 必須のテキスト項目を検証して返します。空白のみは未入力として扱います。
   *
   * @throws IllegalArgumentException 未入力・空白のみ、または最大文字数を超える場合
   */
  static String checkRequiredText(@Nullable String value, int maxLength, String fieldName) {
    String normalized = checkRequiredText(value, fieldName);
    checkMaxLength(normalized, maxLength, fieldName);
    return normalized;
  }

  /**
   * 任意のテキスト項目を検証して返します。null・空文字・空白のみは null に正規化します。
   *
   * @throws IllegalArgumentException 最大文字数を超える場合
   */
  static @Nullable String normalizeOptionalText(
      @Nullable String value, int maxLength, String fieldName) {
    String normalized = blankToNull(value);
    if (normalized != null) {
      checkMaxLength(normalized, maxLength, fieldName);
    }
    return normalized;
  }
}
