package undecided.association.relationshipMgmt.orgRole.internal.organization;

import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.CrudRepository;
import undecided.association.relationshipMgmt.orgRole.spi.OrganizationChangeHistory;
import undecided.supporting.snowflake.SnowflakeId;

/** 組織変更履歴のリポジトリです。条件検索は Specification で組み立てます。 */
public interface OrganizationChangeHistoryRepository
    extends CrudRepository<OrganizationChangeHistory, SnowflakeId>,
        JpaSpecificationExecutor<OrganizationChangeHistory> {}
