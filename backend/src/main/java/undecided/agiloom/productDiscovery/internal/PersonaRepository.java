package undecided.agiloom.productDiscovery.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.Persona;
import undecided.supporting.snowflake.SnowflakeId;

/** Personaエンティティのリポジトリ。 */
public interface PersonaRepository extends JpaRepository<Persona, SnowflakeId> {}
