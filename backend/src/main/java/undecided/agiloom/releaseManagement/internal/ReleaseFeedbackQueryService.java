package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.Feedback;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック（INF-AD-07）の参照サービス。requirementBacklog の FeedbackQueryService と Bean 名が衝突しないよう、
 * ReleaseFeedback で始まる名前にする（docs/plans/issue-788-plan.md F6）。各メソッドの用途はメソッドの Javadoc に書く。
 *
 * <p>参照（UC-AD-016）は関連アクターの ACT-01 従業員・ACT-02 プロダクトオーナー・ACT-05 トラッキング担当の全員に許すため、
 * プロダクトでの役割で絞り込まない（docs/plans/issue-789-plan.md W1）。参照は状態を変えず、イベントも発行しない（UC-AD-016 関連
 * イベント「-」）。
 */
@Service
@Transactional(readOnly = true)
class ReleaseFeedbackQueryService {

  private final ReleaseFeedbackRepository releaseFeedbackRepository;
  private final ReleasePlanRepository releasePlanRepository;

  ReleaseFeedbackQueryService(
      ReleaseFeedbackRepository releaseFeedbackRepository,
      ReleasePlanRepository releasePlanRepository) {
    this.releaseFeedbackRepository = releaseFeedbackRepository;
    this.releasePlanRepository = releasePlanRepository;
  }

  /** ID でフィードバックを返す。フィードバックのコマンド API が保存したフィードバックを読み直して応答にするために使う。 */
  Optional<Feedback> findById(SnowflakeId id) {
    return releaseFeedbackRepository.findById(id);
  }

  /** フィードバックの一覧を、計画や状態で絞り込まずに、作成日時の降順・同じ時刻なら ID の降順で返す（UC-AD-016 基本フロー2）。 */
  List<Feedback> findAll() {
    return releaseFeedbackRepository.findAllByOrderByCreatedAtDescIdDesc();
  }

  /**
   * リリース計画に属するフィードバックを返す（UC-AD-016 基本フロー3・4）。計画の存在を先に確かめ、計画がない場合とフィードバックが
   * ない場合を 404 の文言で区別する。
   *
   * @throws jakarta.persistence.EntityNotFoundException リリース計画が存在しない場合、または計画に指定した ID のフィードバックが
   *     ない（別の計画に属する場合を含む）場合
   */
  Feedback getByReleasePlanIdAndId(SnowflakeId releasePlanId, SnowflakeId feedbackId) {
    ReleasePlanLookup.getExisting(releasePlanRepository, releasePlanId);
    return releaseFeedbackRepository
        .findByIdAndReleasePlanId(feedbackId, releasePlanId)
        .orElseThrow(() -> NotFoundExceptions.feedbackOf(releasePlanId, feedbackId));
  }
}
