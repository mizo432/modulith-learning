package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/** リリース計画の参照サービス。 */
@Service
@Transactional(readOnly = true)
class ReleasePlanQueryService {

  private final ReleasePlanRepository releasePlanRepository;

  ReleasePlanQueryService(ReleasePlanRepository releasePlanRepository) {
    this.releasePlanRepository = releasePlanRepository;
  }

  /** ID でリリース計画を返す。 */
  Optional<ReleasePlan> findById(SnowflakeId id) {
    return releasePlanRepository.findById(id);
  }

  /**
   * リリース計画の一覧を、作成日時の降順・同じ時刻なら ID の降順で返す（UC-AD-003 基本フロー2）。参照はログインユーザー全員に許すため
   * （UC-AD-003 制約1、関連アクターに ACT-01 従業員を含む）、プロダクトでの役割で絞り込まない。
   */
  List<ReleasePlan> findAll() {
    return releasePlanRepository.findAllByOrderByCreatedAtDescIdDesc();
  }
}
