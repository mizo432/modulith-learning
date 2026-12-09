package undecided.agiloom.productDiscovery.internal.query;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.StakeholderRepository;
import undecided.agiloom.productDiscovery.spi.Stakeholder;
import undecided.supporting.snowflake.SnowflakeId;

/** ステークホルダー参照クエリサービス（UC-DIS-016）。 */
@Service
@Transactional(readOnly = true)
public class StakeholderQueryService {

  /** 一覧の並び順（登録日時の降順、同時刻はIDの降順）。 */
  private static final Sort DEFAULT_SORT =
      Sort.by(Sort.Order.desc("registeredAt"), Sort.Order.desc("id"));

  private final StakeholderRepository stakeholderRepository;

  public StakeholderQueryService(StakeholderRepository stakeholderRepository) {
    this.stakeholderRepository = stakeholderRepository;
  }

  public Optional<Stakeholder> findById(@NonNull SnowflakeId id) {
    return stakeholderRepository.findById(id);
  }

  /**
   * ステークホルダーの一覧を取得する。条件が null の場合は、その条件では絞り込まない。条件はカテゴリー（ADR-004）のコード値で、完全一致で絞り込む。
   *
   * @param impactScope 影響範囲（カテゴリーコード）
   * @param contactMethod 連絡方法（カテゴリーコード）
   * @return 登録日時→IDの降順（新着順）に並んだステークホルダー
   */
  public List<Stakeholder> search(@Nullable String impactScope, @Nullable String contactMethod) {
    if (impactScope != null && contactMethod != null) {
      return stakeholderRepository.findByImpactScopeAndContactMethod(
          impactScope, contactMethod, DEFAULT_SORT);
    }
    if (impactScope != null) {
      return stakeholderRepository.findByImpactScope(impactScope, DEFAULT_SORT);
    }
    if (contactMethod != null) {
      return stakeholderRepository.findByContactMethod(contactMethod, DEFAULT_SORT);
    }
    return stakeholderRepository.findAll(DEFAULT_SORT);
  }
}
