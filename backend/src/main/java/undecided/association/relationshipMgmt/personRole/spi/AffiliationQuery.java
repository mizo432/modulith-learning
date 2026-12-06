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

  /**
   * 指定した従業員の所属組織一覧を取得します。
   *
   * <p>主所属・兼務を問わず、終了済みを含む全ての所属を返します（UC-AS-PERSON-009）。
   *
   * @param employeeId 対象従業員のID
   * @return 所属の一覧（所属が無い場合は空リスト）
   */
  List<Affiliation> findByEmployeeId(SnowflakeId employeeId);

  /**
   * 指定した従業員の部署変更履歴（主所属の一覧）を取得します。
   *
   * <p>終了済みの主所属を含み、有効開始日時の新しい順に返します（UC-AS-PERSON-008）。所属の変更は
   * UC-AS-PERSON-007 が主所属の終了と新規作成で表すため、主所属の一覧がそのまま変更履歴になります。
   *
   * @param employeeId 対象従業員のID
   * @return 部署変更履歴（履歴が無い場合は空リスト）
   */
  List<Affiliation> findHistoryByEmployeeId(SnowflakeId employeeId);
}
