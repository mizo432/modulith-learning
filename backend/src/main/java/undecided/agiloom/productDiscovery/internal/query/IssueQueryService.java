package undecided.agiloom.productDiscovery.internal.query;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.IssueRepository;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** 課題参照クエリサービス（UC-DIS-009）。 */
@Service
@Transactional(readOnly = true)
public class IssueQueryService {

  /** 一覧の並び順（作成日時の降順、同時刻はIDの降順）。 */
  private static final Sort DEFAULT_SORT =
      Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

  private final IssueRepository issueRepository;

  public IssueQueryService(IssueRepository issueRepository) {
    this.issueRepository = issueRepository;
  }

  public Optional<Issue> findById(@NonNull SnowflakeId id) {
    return issueRepository.findById(id);
  }

  /**
   * 課題の一覧を取得する。状態が null の場合は絞り込まない。
   *
   * @param status 状態
   * @return 作成日時→IDの降順（新着順）に並んだ課題
   */
  public List<Issue> search(@Nullable IssueStatus status) {
    if (status != null) {
      return issueRepository.findByStatus(status, DEFAULT_SORT);
    }
    return issueRepository.findAll(DEFAULT_SORT);
  }
}
