package undecided.association.relationshipMgmt.personRole.internal.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import undecided.association.relationshipMgmt.personRole.spi.Affiliation;
import undecided.supporting.snowflake.SnowflakeId;

/** 所属のリポジトリです。 */
@Repository
public interface AffiliationRepository extends JpaRepository<Affiliation, SnowflakeId> {

  /**
   * 指定した組織の所属一覧を取得します。
   *
   * @param organizationId 対象組織のID
   * @return 所属の一覧
   */
  List<Affiliation> findByOrganizationId(SnowflakeId organizationId);

  /**
   * 指定した従業員の所属一覧を取得します（主所属・兼務、終了済みを含む）。
   *
   * @param employeeId 対象従業員のID
   * @return 所属の一覧
   */
  List<Affiliation> findByEmployeeId(SnowflakeId employeeId);

  /**
   * 指定した従業員の主所属の一覧を取得します（終了済みを含む）。
   *
   * @param employeeId 対象従業員のID
   * @return 主所属の一覧
   */
  List<Affiliation> findByEmployeeIdAndIsPrimaryTrue(SnowflakeId employeeId);
}
