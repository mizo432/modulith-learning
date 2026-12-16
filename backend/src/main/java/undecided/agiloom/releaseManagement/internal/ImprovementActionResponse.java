package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.agiloom.releaseManagement.spi.ImprovementActionStatus;

/**
 * 改善アクションのレスポンス。ID は JavaScript の Number 精度対策のため文字列で返す。記録・更新のコマンド API（UC-AD-019・
 * UC-AD-020）と参照 API（UC-AD-021）で同じ形を返す。
 *
 * @param id 改善アクションの ID
 * @param retrospectiveId 関連レトロスペクティブの ID
 * @param name アクション名
 * @param content 内容
 * @param assignee 担当者の名前
 * @param dueDate 期限
 * @param status 状態（コード値）
 * @param progress 進捗（UC-AD-020 で更新するまでは null）
 * @param createdBy 作成者（従業員の ID）
 * @param createdAt 作成日時
 * @param updatedAt 更新日時
 */
record ImprovementActionResponse(
    String id,
    String retrospectiveId,
    String name,
    String content,
    String assignee,
    LocalDate dueDate,
    ImprovementActionStatus status,
    @Nullable String progress,
    String createdBy,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {

  static ImprovementActionResponse from(ImprovementAction action) {
    return new ImprovementActionResponse(
        ResponseIds.of(action.getId()),
        ResponseIds.of(action.getRetrospectiveId()),
        action.getName(),
        action.getContent(),
        action.getAssignee(),
        action.getDueDate(),
        action.getStatus(),
        action.getProgress(),
        ResponseIds.of(action.getCreatedBy()),
        action.getCreatedAt(),
        action.getUpdatedAt());
  }
}
