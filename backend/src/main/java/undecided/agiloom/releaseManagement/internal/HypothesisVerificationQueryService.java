package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 仮説検証（INF-AD-06）の参照サービス。各メソッドの用途はメソッドの Javadoc に書く。
 *
 * <p>参照（UC-AD-014）は関連アクターの ACT-01 従業員・ACT-02 プロダクトオーナー・ACT-05 トラッキング担当の全員に許すため、
 * プロダクトでの役割で絞り込まない（docs/plans/issue-787-plan.md W1）。参照は状態を変えず、イベントも発行しない（UC-AD-014 関連
 * イベント「-」）。
 */
@Service
@Transactional(readOnly = true)
class HypothesisVerificationQueryService {

  private final HypothesisVerificationRepository hypothesisVerificationRepository;
  private final ReleasePlanRepository releasePlanRepository;

  HypothesisVerificationQueryService(
      HypothesisVerificationRepository hypothesisVerificationRepository,
      ReleasePlanRepository releasePlanRepository) {
    this.hypothesisVerificationRepository = hypothesisVerificationRepository;
    this.releasePlanRepository = releasePlanRepository;
  }

  /** ID で仮説検証を返す。仮説検証のコマンド API が保存した仮説検証を読み直して応答にするために使う。 */
  Optional<HypothesisVerification> findById(SnowflakeId id) {
    return hypothesisVerificationRepository.findById(id);
  }

  /** 仮説検証の一覧を、計画や状態で絞り込まずに、作成日時の降順・同じ時刻なら ID の降順で返す（UC-AD-014 基本フロー2）。 */
  List<HypothesisVerification> findAll() {
    return hypothesisVerificationRepository.findAllByOrderByCreatedAtDescIdDesc();
  }

  /**
   * リリース計画に属する仮説検証を返す（UC-AD-014 基本フロー3・4）。計画の存在を先に確かめ、計画がない場合と仮説検証がない場合を
   * 404 の文言で区別する。
   *
   * @throws jakarta.persistence.EntityNotFoundException リリース計画が存在しない場合、または計画に指定した ID の仮説検証がない
   *     （別の計画に属する場合を含む）場合
   */
  HypothesisVerification getByReleasePlanIdAndId(
      SnowflakeId releasePlanId, SnowflakeId hypothesisVerificationId) {
    ReleasePlanLookup.getExisting(releasePlanRepository, releasePlanId);
    return hypothesisVerificationRepository
        .findByIdAndReleasePlanId(hypothesisVerificationId, releasePlanId)
        .orElseThrow(
            () ->
                NotFoundExceptions.hypothesisVerificationOf(
                    releasePlanId, hypothesisVerificationId));
  }
}
