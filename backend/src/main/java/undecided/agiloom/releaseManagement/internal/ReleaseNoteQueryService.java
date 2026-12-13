package undecided.agiloom.releaseManagement.internal;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.supporting.snowflake.SnowflakeId;

/** リリースノートの参照サービス。 */
@Service
@Transactional(readOnly = true)
class ReleaseNoteQueryService {

  private final ReleaseNoteRepository releaseNoteRepository;

  ReleaseNoteQueryService(ReleaseNoteRepository releaseNoteRepository) {
    this.releaseNoteRepository = releaseNoteRepository;
  }

  /** ID でリリースノートを返す。 */
  Optional<ReleaseNote> findById(SnowflakeId id) {
    return releaseNoteRepository.findById(id);
  }
}
