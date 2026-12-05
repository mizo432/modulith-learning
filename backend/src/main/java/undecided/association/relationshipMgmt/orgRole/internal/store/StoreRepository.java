package undecided.association.relationshipMgmt.orgRole.internal.store;

import org.springframework.data.repository.CrudRepository;
import undecided.association.relationshipMgmt.orgRole.spi.Store;
import undecided.supporting.snowflake.SnowflakeId;

/** 店舗情報のリポジトリです。 */
public interface StoreRepository extends CrudRepository<Store, SnowflakeId> {

  /**
   * 指定した会社に、指定した名前の店舗が存在するかどうかを返します。
   *
   * @param companyId 会社（組織）のID
   * @param name 店舗名
   * @return 存在する場合は true
   */
  boolean existsByCompanyIdAndName(SnowflakeId companyId, String name);
}
