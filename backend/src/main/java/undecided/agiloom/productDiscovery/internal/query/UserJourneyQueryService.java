package undecided.agiloom.productDiscovery.internal.query;

import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.UserJourneyRepository;
import undecided.agiloom.productDiscovery.spi.UserJourney;
import undecided.supporting.snowflake.SnowflakeId;

/** ユーザージャーニー参照クエリサービス。 */
@Service
@Transactional(readOnly = true)
public class UserJourneyQueryService {

  private final UserJourneyRepository userJourneyRepository;

  public UserJourneyQueryService(UserJourneyRepository userJourneyRepository) {
    this.userJourneyRepository = userJourneyRepository;
  }

  public Optional<UserJourney> findById(@NonNull SnowflakeId id) {
    return userJourneyRepository.findById(id);
  }
}
