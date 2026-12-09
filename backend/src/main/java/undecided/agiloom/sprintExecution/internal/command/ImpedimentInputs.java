package undecided.agiloom.sprintExecution.internal.command;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.Impediment;

/** 障害の入力検証（UC-SP-009 制約1・2）。違反は IllegalArgumentException。 */
final class ImpedimentInputs {

  private ImpedimentInputs() {}

  /** タイトルは必須・空白のみ不可・最大 {@link Impediment#TITLE_MAX_LENGTH} 文字。 */
  static String checkTitle(@Nullable String title) {
    return checkRequiredText(title, Impediment.TITLE_MAX_LENGTH, "title");
  }

  /** 阻害要因は必須・空白のみ不可・最大 {@link Impediment#DESCRIPTION_MAX_LENGTH} 文字。 */
  static String checkDescription(@Nullable String description) {
    return checkRequiredText(description, Impediment.DESCRIPTION_MAX_LENGTH, "description");
  }

  /** 影響は必須・空白のみ不可・最大 {@link Impediment#IMPACT_MAX_LENGTH} 文字。 */
  static String checkImpact(@Nullable String impact) {
    return checkRequiredText(impact, Impediment.IMPACT_MAX_LENGTH, "impact");
  }

  private static String checkRequiredText(@Nullable String value, int maxLength, String name) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException("Impediment " + name + " must not be empty");
    }
    if (value.length() > maxLength) {
      throw new IllegalArgumentException(
          "Impediment " + name + " must be at most " + maxLength + " characters");
    }
    return value;
  }
}
