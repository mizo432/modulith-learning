package undecided.association.relationshipMgmt.personRole.spi;

import java.util.List;
import undecided.supporting.snowflake.SnowflakeId;

/** 所属（従業員と組織の所属関係）の取得を提供するクエリインターフェイスです。 */
public interface AffiliationQuery {

  /**
   * 指定した組織に所属する従業員の所属一覧を取得します。
   *
   * @param organizationId 対象組織のID
   * @return 所属の一覧（所属が無い場合は空リスト）
   */
  List<Affiliation> findByOrganizationId(SnowflakeId organizationId);
}
