package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.Decision;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 意思決定クエリサービス（UC-BL-022）。
 */
@Service
@Transactional(readOnly = true)
class DecisionQueryService {

  private final DecisionRepository decisionRepository;

  DecisionQueryService(@NonNull DecisionRepository decisionRepository) {
    this.decisionRepository = decisionRepository;
  }

  /**
   * チームの意思決定一覧を取得します。
   *
   * @param scrumTeamId スクラムチームID
   * @return 意思決定一覧（作成日時の降順）
   */
  public List<Decision> findByScrumTeamId(@NonNull SnowflakeId scrumTeamId) {
    return decisionRepository.findByScrumTeamId(scrumTeamId);
  }

  /**
   * 意思決定の詳細を取得します。
   *
   * @param decisionId 意思決定ID
   * @return 意思決定（存在する場合）
   */
  public Optional<Decision> findById(@NonNull SnowflakeId decisionId) {
    return decisionRepository.findById(decisionId);
  }
}
