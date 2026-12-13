package undecided.agiloom.outcomeAdaptation.internal;

import java.util.List;
import java.util.Map;
import undecided.agiloom.outcomeAdaptation.spi.BacklogCandidate;
import undecided.agiloom.outcomeAdaptation.spi.ExistingStoryChange;
import undecided.agiloom.outcomeAdaptation.spi.ReviewDecision;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedback;
import undecided.agiloom.outcomeAdaptation.spi.ReviewFeedbackDisposition;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 完了した Sprint Review の結果（UC-SR-014 Sprint Review結果を確認する）の照会結果。
 *
 * @param outcome Sprint Review（デモ対象とデモの成果・参加者を含む）、Sprint Goal、Sprint Backlog（基本フロー3〜7）
 * @param feedbacks フィードバック（記録日時の順、基本フロー8）
 * @param dispositionsByFeedbackId フィードバック ID ごとの対応方針。未決定のフィードバックは含めない（基本フロー9）
 * @param backlogCandidates フィードバックから作成したバックログ候補（作成日時の順、基本フロー10）
 * @param decisions 決定事項と継続確認事項（記録日時の順、基本フロー11・12）
 * @param storyChanges フィードバックに基づく既存 Story の変更記録（変更日時の順）
 */
record SprintReviewResult(
    SprintOutcome outcome,
    List<ReviewFeedback> feedbacks,
    Map<SnowflakeId, ReviewFeedbackDisposition> dispositionsByFeedbackId,
    List<BacklogCandidate> backlogCandidates,
    List<ReviewDecision> decisions,
    List<ExistingStoryChange> storyChanges) {}
