package undecided.agiloom.sprintExecution.internal.command;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.Task;

/** タスクの入力検証（INF-SP-10）。違反は IllegalArgumentException。 */
final class TaskInputs {

  private static final String SUBJECT = "Task";

  private TaskInputs() {}

  /** タイトルは必須・空白のみ不可・最大 {@link Task#TITLE_MAX_LENGTH} 文字。 */
  static String checkTitle(@Nullable String title) {
    return TextInputs.required(title, Task.TITLE_MAX_LENGTH, SUBJECT, "title");
  }

  /** 説明は任意・最大 {@link Task#DESCRIPTION_MAX_LENGTH} 文字。 */
  static @Nullable String checkDescription(@Nullable String description) {
    return TextInputs.optional(description, Task.DESCRIPTION_MAX_LENGTH, SUBJECT, "description");
  }
}
