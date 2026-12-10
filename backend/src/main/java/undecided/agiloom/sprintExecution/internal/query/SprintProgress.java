package undecided.agiloom.sprintExecution.internal.query;

import java.util.List;
import java.util.Map;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.agiloom.sprintExecution.spi.Sprint;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.TaskStatus;

/**
 * スプリントの進捗（UC-SP-014 スプリント進捗を確認する）。
 *
 * @param sprint 対象スプリント
 * @param items 未削除の Sprint Backlog項目（登録日時・IDの昇順）
 * @param statusCounts 状態ごとの項目数。すべての状態をキーに持ち、該当なしは0
 * @param totalItemCount 項目の総数
 * @param doneItemCount 完了した項目の数
 * @param progressRate 進捗率（完了数 × 100 ÷ 総数の小数切り捨て。項目が無ければ0）
 * @param risks 未解消の障害（登録日時・IDの昇順）
 * @param dependencies 依存元・依存先がともに items に含まれる未削除の依存関係（登録日時・IDの昇順）
 */
public record SprintProgress(
    Sprint sprint,
    List<SprintBacklogItem> items,
    Map<TaskStatus, Long> statusCounts,
    long totalItemCount,
    long doneItemCount,
    int progressRate,
    List<Impediment> risks,
    List<Dependency> dependencies) {}
