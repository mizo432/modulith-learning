package undecided.agiloom.priorityDecision.internal;

import java.time.LocalDateTime;
import java.util.List;
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 優先順位の計算結果（UC-PR-008 基本フロー4）。
 *
 * @param scrumTeamId 計算したスクラムチームの ID
 * @param evaluationCriteriaId 計算に使った評価基準の ID
 * @param calculatedBy 計算した従業員の ID
 * @param calculatedAt 計算日時（マイクロ秒に切り捨てた値）
 * @param priorityScores 計算結果を記録して保存した優先順位スコア
 */
record PriorityCalculationResult(
    SnowflakeId scrumTeamId,
    SnowflakeId evaluationCriteriaId,
    SnowflakeId calculatedBy,
    LocalDateTime calculatedAt,
    List<PriorityScore> priorityScores) {}
