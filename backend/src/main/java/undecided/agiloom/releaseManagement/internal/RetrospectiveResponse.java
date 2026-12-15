package undecided.agiloom.releaseManagement.internal;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.agiloom.releaseManagement.spi.RetrospectiveStatus;

/**
 * レトロスペクティブのレスポンス。記録のコマンド API と参照の API で共用する。ID は JavaScript の Number 精度対策のため文字列で
 * 返す。Try はリクエストと同じく JSON では try とする。
 *
 * @param id レトロスペクティブの ID
 * @param sprintId 対象のスプリントの ID
 * @param heldAt 開催日時
 * @param keep Keep（未入力なら null）
 * @param problem Problem（未入力なら null）
 * @param tryItem Try（未入力なら null）
 * @param participantCount 参加者数（未入力なら null）
 * @param status 状態（コード値）
 * @param createdBy 作成者（従業員の ID）
 * @param createdAt 作成日時
 * @param updatedAt 更新日時
 */
record RetrospectiveResponse(
    String id,
    String sprintId,
    LocalDateTime heldAt,
    @Nullable String keep,
    @Nullable String problem,
    @JsonProperty("try") @Nullable String tryItem,
    @Nullable Integer participantCount,
    RetrospectiveStatus status,
    String createdBy,
    LocalDateTime createdAt,
    LocalDateTime updatedAt) {

  static RetrospectiveResponse from(Retrospective retrospective) {
    return new RetrospectiveResponse(
        ResponseIds.of(retrospective.getId()),
        ResponseIds.of(retrospective.getSprintId()),
        retrospective.getHeldAt(),
        retrospective.getKeep(),
        retrospective.getProblem(),
        retrospective.getTryItem(),
        retrospective.getParticipantCount(),
        retrospective.getStatus(),
        ResponseIds.of(retrospective.getCreatedBy()),
        retrospective.getCreatedAt(),
        retrospective.getUpdatedAt());
  }
}
