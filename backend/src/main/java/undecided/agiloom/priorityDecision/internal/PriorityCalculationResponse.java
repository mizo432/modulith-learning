package undecided.agiloom.priorityDecision.internal;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import undecided.agiloom.priorityDecision.spi.PriorityScore;
import undecided.agiloom.priorityDecision.spi.PriorityScoreStatus;

/**
 * 優先順位の計算 API の応答（UC-PR-008 基本フロー4「計算結果を表示する」、docs/plans/issue-1023-plan.md D15）。ID は JavaScript の
 * Number 精度対策のため文字列で返す。
 *
 * @param scrumTeamId 計算したスクラムチームの ID
 * @param evaluationCriteriaId 計算に使った評価基準の ID
 * @param calculatedBy 計算者（従業員の ID）
 * @param calculatedAt 計算日時
 * @param priorityScores 要求項目ごとの計算結果
 */
record PriorityCalculationResponse(
    String scrumTeamId,
    String evaluationCriteriaId,
    String calculatedBy,
    LocalDateTime calculatedAt,
    List<CalculatedScore> priorityScores) {

  static PriorityCalculationResponse from(PriorityCalculationResult result) {
    return new PriorityCalculationResponse(
        ResponseIds.of(result.scrumTeamId()),
        ResponseIds.of(result.evaluationCriteriaId()),
        ResponseIds.of(result.calculatedBy()),
        result.calculatedAt(),
        result.priorityScores().stream().map(CalculatedScore::from).toList());
  }

  /**
   * 1 つの要求項目の計算結果。
   *
   * @param id 優先順位スコアの ID
   * @param backlogItemId 要求項目（バックログアイテム）の ID
   * @param calculatedScore 計算スコア（0〜100、小数 2 桁）
   * @param priority 優先順位
   * @param status 状態（コード値）
   */
  record CalculatedScore(
      String id,
      String backlogItemId,
      BigDecimal calculatedScore,
      int priority,
      PriorityScoreStatus status) {

    /** 計算結果を記録した優先順位スコアから作る。計算スコアと優先順位は必ずある。 */
    static CalculatedScore from(PriorityScore score) {
      return new CalculatedScore(
          ResponseIds.of(score.getId()),
          ResponseIds.of(score.getBacklogItemId()),
          Objects.requireNonNull(score.getCalculatedScore()),
          Objects.requireNonNull(score.getPriority()),
          score.getStatus());
    }
  }
}
