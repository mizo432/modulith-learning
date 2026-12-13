package undecided.agiloom.outcomeAdaptation.internal;

import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;

/**
 * 完了した Sprint Review の結果のレスポンス（UC-SR-014 Sprint Review結果を確認する）。各項目は既存のレスポンスの変換をそのまま使う。
 * ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param sprintReview Sprint Review（デモ対象とデモの成果・参加者を含む、基本フロー6・7）
 * @param outcome Sprint Goal・達成状況・完了 Story・未完了 Story とその理由（基本フロー3〜5）
 * @param feedbacks フィードバックとその対応方針（記録日時の順、基本フロー8・9）
 * @param backlogCandidates 作成されたバックログ候補（基本フロー10）
 * @param decisions 決定事項と継続確認事項（基本フロー11・12）
 * @param storyChanges 既存 Story の変更記録
 */
record SprintReviewResultResponse(
    SprintReviewResponse sprintReview,
    SprintOutcomeResponse outcome,
    List<FeedbackResultResponse> feedbacks,
    List<BacklogCandidateResponse> backlogCandidates,
    List<ReviewDecisionResponse> decisions,
    List<ExistingStoryChangeResponse> storyChanges) {

  static SprintReviewResultResponse from(SprintReviewResult result) {
    return new SprintReviewResultResponse(
        SprintReviewResponse.from(result.outcome().review()),
        SprintOutcomeResponse.from(result.outcome()),
        result.feedbacks().stream()
            .map(
                feedback ->
                    FeedbackResultResponse.from(
                        feedback, result.dispositionsByFeedbackId().get(feedback.getId())))
            .toList(),
        result.backlogCandidates().stream().map(BacklogCandidateResponse::from).toList(),
        result.decisions().stream().map(ReviewDecisionResponse::from).toList(),
        result.storyChanges().stream().map(ExistingStoryChangeResponse::from).toList());
  }

  /**
   * フィードバックとその対応方針（基本フロー8・9）。
   *
   * @param feedback フィードバック
   * @param disposition 対応方針（未決定なら null）
   */
  record FeedbackResultResponse(
      ReviewFeedbackResponse feedback, @Nullable ReviewFeedbackDispositionResponse disposition) {

    static FeedbackResultResponse from(
        ReviewFeedback feedback, @Nullable ReviewFeedbackDisposition disposition) {
      return new FeedbackResultResponse(
          ReviewFeedbackResponse.from(feedback),
          disposition == null ? null : ReviewFeedbackDispositionResponse.from(disposition));
    }
  }
}
