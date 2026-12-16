package undecided.agiloom.priorityDecision.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * EVT-PR-002「評価基準が更新された」（UC-PR-002 後置条件）。
 *
 * <p>EVT-PR-002 のペイロード（criteriaId・updatedBy・updatedAt・reason）を持つ。UC-PR-002 制約2「変更理由・日時を記録する」は、
 * 専用の監査ログを持たず、このイベントをイベント発行ログ（event_publication）に保存するロングタームイベントで担保する。発行ログへの
 * 保存は、モジュール内の受信側（EvaluationCriteriaChangeHistoryListener）があることで行われる（AGENTS.md、
 * docs/plans/issue-1017-plan.md D6）。変更理由は UC 記述に従い必須とする。評価基準はプロダクトごとに定義するため、受信側が対象を特定できるようプロダクトの ID も持つ。
 *
 * @param criteriaId 更新した評価基準の ID
 * @param productId 評価基準を定義したプロダクトの ID
 * @param updatedBy 更新した従業員の ID（PO）
 * @param updatedAt 更新日時
 * @param reason 変更理由
 */
public record EvaluationCriteriaUpdated(
    SnowflakeId criteriaId,
    SnowflakeId productId,
    SnowflakeId updatedBy,
    LocalDateTime updatedAt,
    String reason) {}
