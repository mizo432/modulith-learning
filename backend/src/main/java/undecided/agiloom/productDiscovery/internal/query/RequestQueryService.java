package undecided.agiloom.productDiscovery.internal.query;

import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.RequestRepository;
import undecided.agiloom.productDiscovery.spi.Request;
import undecided.supporting.snowflake.SnowflakeId;

/** 要望参照クエリサービス。 */
@Service
@Transactional(readOnly = true)
public class RequestQueryService {

  private final RequestRepository requestRepository;

  public RequestQueryService(RequestRepository requestRepository) {
    this.requestRepository = requestRepository;
  }

  public Optional<Request> findById(@NonNull SnowflakeId id) {
    return requestRepository.findById(id);
  }
}
