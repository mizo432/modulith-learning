package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.Feedback;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバッククエリサービス（UC-BL-004 の参照基盤）。
 */
@Service
@Transactional(readOnly = true)
class FeedbackQueryService {

  private final FeedbackRepository feedbackRepository;

  FeedbackQueryService(@NonNull FeedbackRepository feedbackRepository) {
    this.feedbackRepository = feedbackRepository;
  }

  /**
   * チームのフィードバック一覧を取得します。
   *
   * @param scrumTeamId スクラムチームID
   * @return フィードバック一覧（作成日時の降順）
   */
  public List<Feedback> findByScrumTeamId(@NonNull SnowflakeId scrumTeamId) {
    return feedbackRepository.findByScrumTeamId(scrumTeamId);
  }

  /**
   * フィードバックの詳細を取得します。
   *
   * @param feedbackId フィードバックID
   * @return フィードバック（存在する場合）
   */
  public Optional<Feedback> findById(@NonNull SnowflakeId feedbackId) {
    return feedbackRepository.findById(feedbackId);
  }
}
