package undecided.agiloom.releaseManagement.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ReleaseSuccessMetric;
import undecided.supporting.snowflake.SnowflakeId;

/** 成功指標（INF-AD-05）の参照サービス。成功指標定義 API（UC-AD-010）が登録した指標を読み直して応答にするために使う。 */
@Service
@Transactional(readOnly = true)
class ReleaseSuccessMetricQueryService {

  private final ReleaseSuccessMetricRepository releaseSuccessMetricRepository;

  ReleaseSuccessMetricQueryService(ReleaseSuccessMetricRepository releaseSuccessMetricRepository) {
    this.releaseSuccessMetricRepository = releaseSuccessMetricRepository;
  }

  /** ID で成功指標を返す。 */
  Optional<ReleaseSuccessMetric> findById(SnowflakeId id) {
    return releaseSuccessMetricRepository.findById(id);
  }
}
