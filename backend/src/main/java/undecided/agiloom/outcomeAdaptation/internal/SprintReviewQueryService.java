package undecided.agiloom.outcomeAdaptation.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Review の参照サービス。 */
@Service
@Transactional(readOnly = true)
class SprintReviewQueryService {

  private final SprintReviewRepository sprintReviewRepository;

  SprintReviewQueryService(SprintReviewRepository sprintReviewRepository) {
    this.sprintReviewRepository = sprintReviewRepository;
  }

  public Optional<SprintReview> findById(SnowflakeId id) {
    return sprintReviewRepository.findById(id);
  }

  /** 対象 Sprint の Sprint Review を返す（UC-SR-001 代替フロー2a）。 */
  public Optional<SprintReview> findBySprintId(SnowflakeId sprintId) {
    return sprintReviewRepository.findBySprintId(sprintId);
  }
}
