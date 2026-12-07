package undecided.agiloom.productDiscovery.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.supporting.snowflake.SnowflakeId;

/** Issueエンティティのリポジトリ。 */
public interface IssueRepository extends JpaRepository<Issue, SnowflakeId> {}
