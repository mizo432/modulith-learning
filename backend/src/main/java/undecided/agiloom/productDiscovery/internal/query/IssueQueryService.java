package undecided.agiloom.productDiscovery.internal.query;

import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.IssueRepository;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.supporting.snowflake.SnowflakeId;

/** 課題参照クエリサービス。 */
@Service
@Transactional(readOnly = true)
public class IssueQueryService {

  private final IssueRepository issueRepository;

  public IssueQueryService(IssueRepository issueRepository) {
    this.issueRepository = issueRepository;
  }

  public Optional<Issue> findById(@NonNull SnowflakeId id) {
    return issueRepository.findById(id);
  }
}
