package undecided.agiloom.productDiscovery.internal.query;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.ProductGoalRepository;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Goal参照クエリサービス（UC-DIS-006）。 */
@Service
@Transactional(readOnly = true)
public class ProductGoalQueryService {

  /** 一覧の並び順（開始日の昇順、同日は作成日時の昇順）。 */
  private static final Sort DEFAULT_SORT =
      Sort.by(Sort.Order.asc("startDate"), Sort.Order.asc("createdAt"));

  private final ProductGoalRepository productGoalRepository;

  public ProductGoalQueryService(ProductGoalRepository productGoalRepository) {
    this.productGoalRepository = productGoalRepository;
  }

  public Optional<ProductGoal> findById(@NonNull SnowflakeId id) {
    return productGoalRepository.findById(id);
  }

  /**
   * Product Goalの一覧を取得する。条件が null の場合は、その条件では絞り込まない。
   *
   * @param productVisionId 所属するProduct VisionのID
   * @param status 状態
   * @return 開始日→作成日時の昇順に並んだProduct Goal
   */
  public List<ProductGoal> search(
      @Nullable SnowflakeId productVisionId, @Nullable ProductGoalStatus status) {
    if (productVisionId != null && status != null) {
      return productGoalRepository.findByProductVisionIdAndStatus(
          productVisionId, status, DEFAULT_SORT);
    }
    if (productVisionId != null) {
      return productGoalRepository.findByProductVisionId(productVisionId, DEFAULT_SORT);
    }
    if (status != null) {
      return productGoalRepository.findByStatus(status, DEFAULT_SORT);
    }
    return productGoalRepository.findAll(DEFAULT_SORT);
  }
}
