package undecided.agiloom.sprintExecution.internal.command;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.SprintScopeChange;

/** Sprint Scope Change の入力検証（INF-SP-13）。違反は IllegalArgumentException。 */
final class SprintScopeChangeInputs {

  private static final String SUBJECT = "SprintScopeChange";

  private SprintScopeChangeInputs() {}

  /** 必須項目が指定されていることを確かめる。 */
  static <T> T requireNonNull(@Nullable T value, String name) {
    if (value == null) {
      throw new IllegalArgumentException(SUBJECT + " " + name + " must not be null");
    }
    return value;
  }

  /** 理由は任意・最大 {@link SprintScopeChange#REASON_MAX_LENGTH} 文字。 */
  static @Nullable String checkReason(@Nullable String reason) {
    return TextInputs.optional(reason, SprintScopeChange.REASON_MAX_LENGTH, SUBJECT, "reason");
  }
}
