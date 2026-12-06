package undecided.association.relationshipMgmt.partyRole.internal.role;

import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.CrudRepository;
import undecided.association.relationshipMgmt.partyRole.spi.role.RoleChangeHistory;
import undecided.supporting.snowflake.SnowflakeId;

/** ロール変更履歴のリポジトリです。条件検索は Specification で組み立てます。 */
public interface RoleChangeHistoryRepository
    extends CrudRepository<RoleChangeHistory, SnowflakeId>,
        JpaSpecificationExecutor<RoleChangeHistory> {}
