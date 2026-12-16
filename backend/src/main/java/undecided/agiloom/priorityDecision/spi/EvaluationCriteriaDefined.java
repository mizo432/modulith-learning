package undecided.agiloom.priorityDecision.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-PR-001「評価基準が定義された」（UC-PR-001 後置条件）。
 *
 * <p>EVT-PR-001 のペイロード（criteriaId・definedBy・definedAt）を持つ。評価基準はプロダクトごとに定義するため、受信側が対象を
 * 特定できるようプロダクトの ID も持つ（docs/plans/issue-1016-plan.md）。
 *
 * @param criteriaId 登録した評価基準の ID
 * @param productId 評価基準を定義したプロダクトの ID
 * @param definedBy 定義した従業員の ID（PO）
 * @param definedAt 定義日時
 */
public record EvaluationCriteriaDefined(
    SnowflakeId criteriaId, SnowflakeId productId, SnowflakeId definedBy, LocalDateTime definedAt) {}
