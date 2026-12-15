package undecided.agiloom.releaseManagement.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.Feedback;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック（INF-AD-07）の参照サービス。requirementBacklog の FeedbackQueryService と Bean 名が衝突しないよう、
 * ReleaseFeedback で始まる名前にする（docs/plans/issue-788-plan.md F6）。
 */
@Service
@Transactional(readOnly = true)
class ReleaseFeedbackQueryService {

  private final ReleaseFeedbackRepository releaseFeedbackRepository;

  ReleaseFeedbackQueryService(ReleaseFeedbackRepository releaseFeedbackRepository) {
    this.releaseFeedbackRepository = releaseFeedbackRepository;
  }

  /** ID でフィードバックを返す。フィードバックのコマンド API が保存したフィードバックを読み直して応答にするために使う。 */
  Optional<Feedback> findById(SnowflakeId id) {
    return releaseFeedbackRepository.findById(id);
  }
}
