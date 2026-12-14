package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 成功指標（INF-AD-05）の参照サービス。各メソッドの用途はメソッドの Javadoc に書く。
 *
 * <p>参照（UC-AD-012）は関連アクターの ACT-01 従業員・ACT-02 プロダクトオーナー・ACT-05 トラッキング担当の全員に許すため、
 * プロダクトでの役割で絞り込まない（docs/plans/issue-785-plan.md V1）。参照は状態を変えず、イベントも発行しない（UC-AD-012 関連
 * イベント「-」）。
 */
@Service
@Transactional(readOnly = true)
class ReleaseSuccessMetricQueryService {

  private final ReleaseSuccessMetricRepository releaseSuccessMetricRepository;
  private final ReleasePlanRepository releasePlanRepository;

  ReleaseSuccessMetricQueryService(
      ReleaseSuccessMetricRepository releaseSuccessMetricRepository,
      ReleasePlanRepository releasePlanRepository) {
    this.releaseSuccessMetricRepository = releaseSuccessMetricRepository;
    this.releasePlanRepository = releasePlanRepository;
  }

  /** ID で成功指標を返す。成功指標のコマンド API が保存した指標を読み直して応答にするために使う。 */
  Optional<ReleaseSuccessMetric> findById(SnowflakeId id) {
    return releaseSuccessMetricRepository.findById(id);
  }

  /** 成功指標の一覧を、計画や状態で絞り込まずに、作成日時の降順・同じ時刻なら ID の降順で返す（UC-AD-012 基本フロー2）。 */
  List<ReleaseSuccessMetric> findAll() {
    return releaseSuccessMetricRepository.findAllByOrderByCreatedAtDescIdDesc();
  }

  /**
   * リリース計画に属する成功指標を返す（UC-AD-012 基本フロー3・4）。計画の存在を先に確かめ、計画がない場合と指標がない場合を
   * 404 の文言で区別する。
   *
   * @throws jakarta.persistence.EntityNotFoundException リリース計画が存在しない場合、または計画に指定した ID の成功指標がない
   *     （別の計画に属する場合を含む）場合
   */
  ReleaseSuccessMetric getByReleasePlanIdAndId(
      SnowflakeId releasePlanId, SnowflakeId successMetricId) {
    ReleasePlanLookup.getExisting(releasePlanRepository, releasePlanId);
    return releaseSuccessMetricRepository
        .findByIdAndReleasePlanId(successMetricId, releasePlanId)
        .orElseThrow(() -> NotFoundExceptions.successMetricOf(releasePlanId, successMetricId));
  }
}
