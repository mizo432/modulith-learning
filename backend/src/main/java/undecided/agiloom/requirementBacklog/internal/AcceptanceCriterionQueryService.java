package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.AcceptanceCriterion;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 受入条件の参照サービス（UC-BL-015）。
 */
@Service
@Transactional(readOnly = true)
class AcceptanceCriterionQueryService {

  private final AcceptanceCriterionRepository acceptanceCriterionRepository;

  AcceptanceCriterionQueryService(
      @NonNull AcceptanceCriterionRepository acceptanceCriterionRepository) {
    this.acceptanceCriterionRepository = acceptanceCriterionRepository;
  }

  List<AcceptanceCriterion> findByBacklogItemId(@NonNull SnowflakeId backlogItemId) {
    return acceptanceCriterionRepository.findByBacklogItemId(backlogItemId);
  }
}
