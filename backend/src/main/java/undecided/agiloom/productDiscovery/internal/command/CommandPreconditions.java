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
}
