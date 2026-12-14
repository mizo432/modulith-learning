package undecided.agiloom.releaseManagement.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;
import undecided.supporting.snowflake.SnowflakeId;

/** 仮説検証（INF-AD-06）の参照サービス。各メソッドの用途はメソッドの Javadoc に書く。 */
@Service
@Transactional(readOnly = true)
class HypothesisVerificationQueryService {

  private final HypothesisVerificationRepository hypothesisVerificationRepository;

  HypothesisVerificationQueryService(
      HypothesisVerificationRepository hypothesisVerificationRepository) {
    this.hypothesisVerificationRepository = hypothesisVerificationRepository;
  }

  /** ID で仮説検証を返す。仮説検証のコマンド API が保存した仮説検証を読み直して応答にするために使う。 */
  Optional<HypothesisVerification> findById(SnowflakeId id) {
    return hypothesisVerificationRepository.findById(id);
  }
}
