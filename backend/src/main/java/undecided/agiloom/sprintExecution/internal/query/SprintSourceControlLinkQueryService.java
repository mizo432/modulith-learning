package undecided.agiloom.sprintExecution.internal.query;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemSourceControlLinkRepository;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItemSourceControlLink;
import undecided.supporting.snowflake.SnowflakeId;

/** ソース管理情報の関連付けの参照サービス（UC-SP-018 の関連付け結果の再読込用）。 */
@Service
@Transactional(readOnly = true)
public class SprintSourceControlLinkQueryService {

  private final SprintBacklogItemSourceControlLinkRepository linkRepository;

  public SprintSourceControlLinkQueryService(
      SprintBacklogItemSourceControlLinkRepository linkRepository) {
    this.linkRepository = linkRepository;
  }

  public Optional<SprintBacklogItemSourceControlLink> findById(SnowflakeId id) {
    return linkRepository.findById(id);
  }
}
