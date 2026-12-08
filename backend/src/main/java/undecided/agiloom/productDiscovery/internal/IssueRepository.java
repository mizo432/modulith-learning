package undecided.agiloom.productDiscovery.internal;

import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** Issueエンティティのリポジトリ。 */
public interface IssueRepository extends JpaRepository<Issue, SnowflakeId> {

  List<Issue> findByStatus(IssueStatus status, Sort sort);
}
