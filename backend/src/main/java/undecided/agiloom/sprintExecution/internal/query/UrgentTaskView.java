package undecided.agiloom.sprintExecution.internal.query;

import java.util.List;
import undecided.agiloom.sprintExecution.spi.Task;
import undecided.agiloom.sprintExecution.spi.TaskAssignment;

/**
 * Urgent タスクとその担当割り当て（UC-SP-022 Urgentタスクを参照する）。
 *
 * @param task Urgent タスク
 * @param assignments そのタスクの担当割り当て。担当者がいない場合は空
 */
public record UrgentTaskView(Task task, List<TaskAssignment> assignments) {}
