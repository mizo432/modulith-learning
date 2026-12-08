package undecided.agiloom.productDiscovery.internal.command;

import static com.github.mizo432.shared.common.precondition.StringPrecondition.checkNonEmpty;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.productDiscovery.spi.Issue;

/** 課題の登録・更新で共通する入力の検証と整形（項目辞書 2.4）。 */
final class IssueInputs {

  private IssueInputs() {}

  /** 課題名の必須・最大長を検証します。違反は IllegalArgumentException。 */
  static void checkTitle(@Nullable String title) {
    // checkNonEmpty は null を素通しするため、必須項目の null は先に弾く
    if (title == null) {
      throw new IllegalArgumentException("Issue title must not be null");
    }
    checkNonEmpty(title, () -> new IllegalArgumentException("Issue title must not be empty"));
    checkMaxLength(title, Issue.TITLE_MAX_LENGTH, "Issue title");
  }

  /** 任意項目の空文字・空白のみを null に揃えます。 */
  static @Nullable String blankToNull(@Nullable String value) {
    return value == null || value.isBlank() ? null : value;
  }

  static void checkMaxLength(String value, int maxLength, String fieldName) {
    if (value.length() > maxLength) {
      throw new IllegalArgumentException(
          fieldName + " must be at most " + maxLength + " characters");
    }
  }
}
