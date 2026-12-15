package undecided.agiloom.releaseManagement.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション（INF-AD-09）の参照サービス。参照の UC（UC-AD-021）は範囲外のため、改善アクションのコマンド API が保存した改善
 * アクションを読み直して応答にするための {@link #findById} だけを持つ（docs/plans/issue-792-plan.md）。
 */
@Service
@Transactional(readOnly = true)
class ImprovementActionQueryService {

  private final ImprovementActionRepository improvementActionRepository;

  ImprovementActionQueryService(ImprovementActionRepository improvementActionRepository) {
    this.improvementActionRepository = improvementActionRepository;
  }

  /** ID で改善アクションを返す。改善アクションのコマンド API が保存した改善アクションを読み直して応答にするために使う。 */
  Optional<ImprovementAction> findById(SnowflakeId id) {
    return improvementActionRepository.findById(id);
  }
}
