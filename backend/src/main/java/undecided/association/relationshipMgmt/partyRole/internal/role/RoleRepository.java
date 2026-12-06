package undecided.association.relationshipMgmt.partyRole.internal.role;

import org.springframework.data.repository.CrudRepository;
import undecided.association.relationshipMgmt.partyRole.spi.role.Role;
import undecided.supporting.snowflake.SnowflakeId;

public interface RoleRepository extends CrudRepository<Role, SnowflakeId> {

  /**
   * 指定したロールコードのロール定義が存在するかどうかを返します。
   *
   * @param roleCode ロールコード
   * @return 存在する場合は true
   */
  boolean existsByRoleCode(String roleCode);
}
