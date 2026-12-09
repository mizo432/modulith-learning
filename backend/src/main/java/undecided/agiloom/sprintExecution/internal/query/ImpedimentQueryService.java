package undecided.agiloom.sprintExecution.internal.query;

import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.ImpedimentRepository;
import undecided.agiloom.sprintExecution.spi.Impediment;
import undecided.supporting.snowflake.SnowflakeId;

/** 障害の参照サービス。 */
@Service
@Transactional(readOnly = true)
public class ImpedimentQueryService {

  private final ImpedimentRepository impedimentRepository;

  public ImpedimentQueryService(ImpedimentRepository impedimentRepository) {
    this.impedimentRepository = impedimentRepository;
  }

  public Optional<Impediment> findById(SnowflakeId id) {
    return impedimentRepository.findById(id);
  }
}
