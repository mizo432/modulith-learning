package undecided.agiloom.productDiscovery.internal.query;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.HypothesisRepository;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** 仮説参照クエリサービス（UC-DIS-012）。 */
@Service
@Transactional(readOnly = true)
public class HypothesisQueryService {

  /** 一覧の並び順（作成日時の降順、同時刻はIDの降順）。 */
  private static final Sort DEFAULT_SORT =
      Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

  private final HypothesisRepository hypothesisRepository;

  public HypothesisQueryService(HypothesisRepository hypothesisRepository) {
    this.hypothesisRepository = hypothesisRepository;
  }

  public Optional<Hypothesis> findById(@NonNull SnowflakeId id) {
    return hypothesisRepository.findById(id);
  }

  /**
   * 仮説の一覧を取得する。条件が null の場合は、その条件では絞り込まない。
   *
   * @param issueId 関連する課題のID
   * @param status 状態
   * @return 作成日時→IDの降順（新着順）に並んだ仮説
   */
  public List<Hypothesis> search(
      @Nullable SnowflakeId issueId, @Nullable HypothesisStatus status) {
    if (issueId != null && status != null) {
      return hypothesisRepository.findByIssueIdAndStatus(issueId, status, DEFAULT_SORT);
    }
    if (issueId != null) {
      return hypothesisRepository.findByIssueId(issueId, DEFAULT_SORT);
    }
    if (status != null) {
      return hypothesisRepository.findByStatus(status, DEFAULT_SORT);
    }
    return hypothesisRepository.findAll(DEFAULT_SORT);
  }
}
