package undecided.agiloom.sprintExecution.internal;

import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItemSourceControlLink;
import undecided.supporting.snowflake.SnowflakeId;

/** Sprint Backlog項目のソース管理情報の関連付けのリポジトリ（UC-SP-018）。 */
public interface SprintBacklogItemSourceControlLinkRepository
    extends CrudRepository<SprintBacklogItemSourceControlLink, SnowflakeId> {

  boolean existsBySprintBacklogItemIdAndLinkTypeAndIdentifier(
      SnowflakeId sprintBacklogItemId, SourceControlLinkType linkType, String identifier);
}
