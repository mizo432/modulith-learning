package undecided.association.relationshipMgmt.spi.party.org.dto;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 組織更新のコマンドインターフェースです。
 *
 * <p>このインターフェースは、組織（Org）を更新するために使用されます。
 */
public interface UpdateOrgCommand {

  /**
   * 組織を更新します。
   *
   * @param partyId 更新対象のパーティID
   * @param orgDto 組織情報のDTO。orgName、orgCode、orgTypeCode、parentOrgIdが更新対象です（statusは無効化のユースケースで変更するため更新対象外です）。
   */
  void update(SnowflakeId partyId, OrgDto orgDto);
}
