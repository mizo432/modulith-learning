package undecided.agiloom.releaseManagement.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.supporting.snowflake.SnowflakeId;

/** レトロスペクティブ（INF-AD-08）の参照サービス。各メソッドの用途はメソッドの Javadoc に書く。 */
@Service
@Transactional(readOnly = true)
class RetrospectiveQueryService {

  private final RetrospectiveRepository retrospectiveRepository;

  RetrospectiveQueryService(RetrospectiveRepository retrospectiveRepository) {
    this.retrospectiveRepository = retrospectiveRepository;
  }

  /** ID でレトロスペクティブを返す。記録のコマンド API が保存したレトロスペクティブを読み直して応答にするために使う。 */
  Optional<Retrospective> findById(SnowflakeId id) {
    return retrospectiveRepository.findById(id);
  }
}
