package undecided.agiloom.priorityDecision.internal;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.priorityDecision.spi.RiskAssessment;
import undecided.agiloom.priorityDecision.spi.RiskLevel;

/**
 * リスク評価結果（INF-PR-04）の API の応答（UC-PR-006 リスクを評価する）。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param id リスク評価結果の ID
 * @param backlogItemId 評価した要求項目（バックログアイテム）の ID
 * @param riskLevel リスクレベル（コード値）
 * @param probability 発生確率（未評価なら null）
 * @param impact 影響度（未評価なら null）
 * @param evaluatedBy 評価者（従業員の ID）
 * @param evaluatedAt 評価日時
 */
record RiskAssessmentResponse(
    String id,
    String backlogItemId,
    RiskLevel riskLevel,
    @Nullable BigDecimal probability,
    @Nullable BigDecimal impact,
    String evaluatedBy,
    LocalDateTime evaluatedAt) {

  static RiskAssessmentResponse from(RiskAssessment assessment) {
    return new RiskAssessmentResponse(
        ResponseIds.of(assessment.getId()),
        ResponseIds.of(assessment.getBacklogItemId()),
        assessment.getRiskLevel(),
        assessment.getProbability(),
        assessment.getImpact(),
        ResponseIds.of(assessment.getEvaluatedBy()),
        assessment.getEvaluatedAt());
  }
}
