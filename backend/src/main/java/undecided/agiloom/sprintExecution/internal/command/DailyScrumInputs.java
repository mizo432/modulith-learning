package undecided.agiloom.sprintExecution.internal.command;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.DailyScrum;

/** デイリースクラムの記録の入力検証（UC-SP-016 代替フロー3a・制約1・2）。違反は IllegalArgumentException。 */
final class DailyScrumInputs {

  private DailyScrumInputs() {}

  /** 状況は必須・空白のみ不可・最大 {@link DailyScrum#GOAL_STATUS_MAX_LENGTH} 文字。 */
  static String checkGoalStatus(@Nullable String goalStatus) {
    if (goalStatus == null || goalStatus.isBlank()) {
      throw new IllegalArgumentException("DailyScrum goalStatus must not be empty");
    }
    return checkMaxLength(goalStatus, DailyScrum.GOAL_STATUS_MAX_LENGTH, "goalStatus");
  }

  /** 昨日の作業は任意・最大 {@link DailyScrum#YESTERDAY_WORK_MAX_LENGTH} 文字。 */
  static @Nullable String checkYesterdayWork(@Nullable String yesterdayWork) {
    return checkOptional(yesterdayWork, DailyScrum.YESTERDAY_WORK_MAX_LENGTH, "yesterdayWork");
  }

  /** 今日の予定は任意・最大 {@link DailyScrum#TODAY_WORK_MAX_LENGTH} 文字。 */
  static @Nullable String checkTodayWork(@Nullable String todayWork) {
    return checkOptional(todayWork, DailyScrum.TODAY_WORK_MAX_LENGTH, "todayWork");
  }

  /** 障害は任意・最大 {@link DailyScrum#BLOCKERS_MAX_LENGTH} 文字。 */
  static @Nullable String checkBlockers(@Nullable String blockers) {
    return checkOptional(blockers, DailyScrum.BLOCKERS_MAX_LENGTH, "blockers");
  }

  /** 計画調整は任意・最大 {@link DailyScrum#PLAN_ADJUSTMENT_MAX_LENGTH} 文字。 */
  static @Nullable String checkPlanAdjustment(@Nullable String planAdjustment) {
    return checkOptional(planAdjustment, DailyScrum.PLAN_ADJUSTMENT_MAX_LENGTH, "planAdjustment");
  }

  private static @Nullable String checkOptional(
      @Nullable String value, int maxLength, String name) {
    return value == null ? null : checkMaxLength(value, maxLength, name);
  }

  private static String checkMaxLength(String value, int maxLength, String name) {
    if (value.length() > maxLength) {
      throw new IllegalArgumentException(
          "DailyScrum " + name + " must be at most " + maxLength + " characters");
    }
    return value;
  }
}
