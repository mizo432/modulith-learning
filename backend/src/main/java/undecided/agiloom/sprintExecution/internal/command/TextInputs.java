package undecided.agiloom.sprintExecution.internal.command;

import org.jspecify.annotations.Nullable;

/**
 * テキスト項目の共通入力検証。違反は IllegalArgumentException。
 *
 * <p>メッセージは「{@code <subject> <name> must not be empty}」「{@code <subject> <name> must be at most <n>
 * characters}」の形式とする。
 */
final class TextInputs {

  private TextInputs() {}

  /** 必須・空白のみ不可・最大 {@code maxLength} 文字の項目を検証する。 */
  static String required(@Nullable String value, int maxLength, String subject, String name) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(subject + " " + name + " must not be empty");
    }
    return checkMaxLength(value, maxLength, subject, name);
  }

  /** 任意・最大 {@code maxLength} 文字の項目を検証する（null はそのまま返す）。 */
  static @Nullable String optional(
      @Nullable String value, int maxLength, String subject, String name) {
    return value == null ? null : checkMaxLength(value, maxLength, subject, name);
  }

  private static String checkMaxLength(String value, int maxLength, String subject, String name) {
    if (value.length() > maxLength) {
      throw new IllegalArgumentException(
          subject + " " + name + " must be at most " + maxLength + " characters");
    }
    return value;
  }
}
