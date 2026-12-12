package undecided.agiloom.outcomeAdaptation.internal;

import static undecided.agiloom.outcomeAdaptation.internal.SprintReviewResponse.idString;

import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidate;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidateType;

/**
 * バックログ候補のレスポンス（UC-SR-010 基本フロー9・10、INF-SR-07）。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param id バックログ候補の ID
 * @param feedbackId 元のフィードバックの ID
 * @param type 種類のコード値
 * @param title タイトル
 * @param description 説明（省略したときは null）
 * @param priority 優先順位
 * @param createdAt 作成日時
 */
record BacklogCandidateResponse(
    String id,
    String feedbackId,
    BacklogCandidateType type,
    String title,
    @Nullable String description,
    int priority,
    LocalDateTime createdAt) {

  static BacklogCandidateResponse from(BacklogCandidate candidate) {
    return new BacklogCandidateResponse(
        idString(candidate.getId()),
        idString(candidate.getFeedbackId()),
        candidate.getType(),
        candidate.getTitle(),
        candidate.getDescription(),
        candidate.getPriority(),
        candidate.getCreatedAt());
  }
}
