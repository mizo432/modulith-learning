package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * デプロイ結果（INF-AD-03）の参照サービス。デプロイ実行 API（UC-AD-007）が登録した結果を読み直して応答にするためと、デプロイ結果の
 * 参照（UC-AD-008）に使う。
 *
 * <p>参照（UC-AD-008）は関連アクターの ACT-02 プロダクトオーナー・ACT-04 開発者・ACT-05 トラッキング担当の全員に許すため、プロダクトでの
 * 役割で絞り込まない（docs/plans/issue-781-plan.md V1・V2）。参照では ES-04 に問い合わせず、UC-AD-007 が登録した結果をそのまま返す
 * （同 V3）。
 */
@Service
@Transactional(readOnly = true)
class DeployResultQueryService {

  private final DeployResultRepository deployResultRepository;

  DeployResultQueryService(DeployResultRepository deployResultRepository) {
    this.deployResultRepository = deployResultRepository;
  }

  /** ID でデプロイ結果を返す。 */
  Optional<DeployResult> findById(SnowflakeId id) {
    return deployResultRepository.findById(id);
  }

  /** デプロイ結果の一覧を、状態で絞り込まずに、作成日時の降順・同じ時刻なら ID の降順で返す（UC-AD-008 基本フロー2）。 */
  List<DeployResult> findAll() {
    return deployResultRepository.findAllByOrderByCreatedAtDescIdDesc();
  }

  /**
   * ID でデプロイ結果を返す（UC-AD-008 基本フロー3・4）。
   *
   * @throws jakarta.persistence.EntityNotFoundException デプロイ結果が存在しない場合
   */
  DeployResult getById(SnowflakeId id) {
    return deployResultRepository
        .findById(id)
        .orElseThrow(() -> NotFoundExceptions.deployResult(id));
  }
}
