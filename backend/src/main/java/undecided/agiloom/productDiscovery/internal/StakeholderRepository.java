package undecided.agiloom.productDiscovery.internal;

import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.productDiscovery.spi.Stakeholder;
import undecided.supporting.snowflake.SnowflakeId;

/** Stakeholderエンティティのリポジトリ。 */
public interface StakeholderRepository extends JpaRepository<Stakeholder, SnowflakeId> {

  List<Stakeholder> findByImpactScope(String impactScope, Sort sort);

  List<Stakeholder> findByContactMethod(String contactMethod, Sort sort);

  List<Stakeholder> findByImpactScopeAndContactMethod(
      String impactScope, String contactMethod, Sort sort);
}
