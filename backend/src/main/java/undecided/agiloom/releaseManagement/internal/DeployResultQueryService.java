package undecided.agiloom.releaseManagement.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.supporting.snowflake.SnowflakeId;

/** デプロイ結果（INF-AD-03）の参照サービス。デプロイ実行 API が、登録した結果を読み直して応答にするために使う。 */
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
}
