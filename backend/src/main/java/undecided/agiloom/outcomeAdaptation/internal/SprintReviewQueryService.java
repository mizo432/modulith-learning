package undecided.agiloom.outcomeAdaptation.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review の参照サービス。
 *
 * <p>応答への変換は呼び出し側（トランザクションの外）で行うため、準備内容（デモ対象・未完了項目）と Review議題の
 * 遅延読み込みのコレクションをこのトランザクションの中で読み込んでから返す。
 */
@Service
@Transactional(readOnly = true)
class SprintReviewQueryService {

  private final SprintReviewRepository sprintReviewRepository;

  SprintReviewQueryService(SprintReviewRepository sprintReviewRepository) {
    this.sprintReviewRepository = sprintReviewRepository;
  }

  public Optional<SprintReview> findById(SnowflakeId id) {
    return sprintReviewRepository.findById(id).map(SprintReviewQueryService::loadPreparation);
  }

  /** 対象 Sprint の Sprint Review を返す（UC-SR-001 代替フロー2a、UC-SR-002 4a）。 */
  public Optional<SprintReview> findBySprintId(SnowflakeId sprintId) {
    return sprintReviewRepository
        .findBySprintId(sprintId)
        .map(SprintReviewQueryService::loadPreparation);
  }

  /**
   * 遅延読み込みのコレクションを初期化する。複数の List を 1 回のフェッチで読み込むと Hibernate が複数の bag の
   * 同時フェッチを拒否するため、コレクションごとに読み込む。
   */
  private static SprintReview loadPreparation(SprintReview review) {
    review.getDemoTargets().size();
    review.getIncompleteItems().size();
    review.getAgendaItems().size();
    return review;
  }
}
