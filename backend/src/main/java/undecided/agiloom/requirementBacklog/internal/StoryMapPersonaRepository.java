package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.requirementBacklog.spi.StoryMapPersona;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Map Persona（対応表）リポジトリ（UC-BL-023、INF-BL-19）。 */
interface StoryMapPersonaRepository extends JpaRepository<StoryMapPersona, SnowflakeId> {

  List<StoryMapPersona> findByStoryMapIdOrderByCreatedAtAsc(SnowflakeId storyMapId);

  Optional<StoryMapPersona> findByStoryMapIdAndPersonaId(SnowflakeId storyMapId, SnowflakeId personaId);

  void deleteByStoryMapId(SnowflakeId storyMapId);
}
