package undecided.agiloom.sprintExecution.internal.command;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.SprintGoal;

/** Sprint Goal の入力検証（UC-SP-004 設定・UC-SP-005 更新で共用）。違反は IllegalArgumentException。 */
final class SprintGoalInputs {

  private SprintGoalInputs() {}

  /** 目的は必須・空白のみ不可・最大 {@link SprintGoal#GOAL_DESCRIPTION_MAX_LENGTH} 文字。 */
  static String checkGoalDescription(@Nullable String goalDescription) {
    if (goalDescription == null || goalDescription.isBlank()) {
      throw new IllegalArgumentException("Sprint Goal goalDescription must not be empty");
    }
    checkMaxLength(goalDescription, SprintGoal.GOAL_DESCRIPTION_MAX_LENGTH, "goalDescription");
    return goalDescription;
  }

  /** 関連項目は任意。指定する場合は空白のみ不可・最大 {@link SprintGoal#RELATED_ITEMS_MAX_LENGTH} 文字。 */
  static @Nullable String checkRelatedItems(@Nullable String relatedItems) {
    if (relatedItems != null) {
      if (relatedItems.isBlank()) {
        throw new IllegalArgumentException("Sprint Goal relatedItems must not be blank");
      }
      checkMaxLength(relatedItems, SprintGoal.RELATED_ITEMS_MAX_LENGTH, "relatedItems");
    }
    return relatedItems;
  }

  private static void checkMaxLength(String value, int maxLength, String name) {
    if (value.length() > maxLength) {
      throw new IllegalArgumentException(
          "Sprint Goal " + name + " must be at most " + maxLength + " characters");
    }
  }
}
