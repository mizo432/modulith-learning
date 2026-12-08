package undecided.agiloom.productDiscovery.internal.command;

import static com.github.mizo432.shared.common.precondition.StringPrecondition.checkNonEmpty;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.blankToNull;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.checkMaxLength;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.productDiscovery.spi.Hypothesis;

/** 仮説の作成・更新で共通する入力の検証と整形（項目辞書 2.5、UC-DIS-010／011 の制約）。 */
final class HypothesisInputs {

  private HypothesisInputs() {}

  /**
   * 仮説名の必須・最大長を検証して返します。
   *
   * @throws IllegalArgumentException 未入力または最大文字数を超える場合
   */
  static String checkTitle(@Nullable String title) {
    // checkNonEmpty は null を素通しするため、必須項目の null は先に弾く
    if (title == null) {
      throw new IllegalArgumentException("Hypothesis title must not be null");
    }
    checkNonEmpty(title, () -> new IllegalArgumentException("Hypothesis title must not be empty"));
    checkMaxLength(title, Hypothesis.TITLE_MAX_LENGTH, "Hypothesis title");
    return title;
  }

  /**
   * 検証方法の必須・最大長を検証して返します（UC-DIS-010／011 の制約で必須）。
   *
   * @throws IllegalArgumentException 未入力・空白のみ、または最大文字数を超える場合
   */
  static String checkVerificationMethod(@Nullable String verificationMethod) {
    String value = blankToNull(verificationMethod);
    if (value == null) {
      throw new IllegalArgumentException("Hypothesis verificationMethod must not be blank");
    }
    checkMaxLength(
        value, Hypothesis.VERIFICATION_METHOD_MAX_LENGTH, "Hypothesis verificationMethod");
    return value;
  }
}
