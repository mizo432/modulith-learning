package undecided.agiloom.sprintExecution.internal.command;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.Impediment;

/** 障害の入力検証（UC-SP-009 制約1・2）。違反は IllegalArgumentException。 */
final class ImpedimentInputs {

  private static final String SUBJECT = "Impediment";

  private ImpedimentInputs() {}

  /** タイトルは必須・空白のみ不可・最大 {@link Impediment#TITLE_MAX_LENGTH} 文字。 */
  static String checkTitle(@Nullable String title) {
    return TextInputs.required(title, Impediment.TITLE_MAX_LENGTH, SUBJECT, "title");
  }

  /** 阻害要因は必須・空白のみ不可・最大 {@link Impediment#DESCRIPTION_MAX_LENGTH} 文字。 */
  static String checkDescription(@Nullable String description) {
    return TextInputs.required(
        description, Impediment.DESCRIPTION_MAX_LENGTH, SUBJECT, "description");
  }

  /** 影響は必須・空白のみ不可・最大 {@link Impediment#IMPACT_MAX_LENGTH} 文字。 */
  static String checkImpact(@Nullable String impact) {
    return TextInputs.required(impact, Impediment.IMPACT_MAX_LENGTH, SUBJECT, "impact");
  }
}
