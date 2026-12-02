package undecided.agiloom.productDiscovery.internal.query;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.PersonaRepository;
import undecided.agiloom.productDiscovery.spi.Persona;
import undecided.supporting.snowflake.SnowflakeId;

/** ペルソナ参照クエリサービス。 */
@Service
@Transactional(readOnly = true)
public class PersonaQueryService {

  private final PersonaRepository personaRepository;

  public PersonaQueryService(PersonaRepository personaRepository) {
    this.personaRepository = personaRepository;
  }

  public Optional<Persona> findById(@NonNull SnowflakeId id) {
    throw new UnsupportedOperationException("not implemented");
  }

  public List<Persona> findAll(Pageable pageable) {
    throw new UnsupportedOperationException("not implemented");
  }
}
