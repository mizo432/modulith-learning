package undecided.association.relationshipMgmt.spi.party.org.dto;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 組織無効化のコマンドインターフェースです。
 *
 * <p>このインターフェースは、組織（Org）を無効化するために使用されます。
 */
public interface InvalidateOrgCommand {

  /**
   * 組織を無効化します。
   *
   * @param partyId 無効化対象のパーティID
   */
  void invalidate(SnowflakeId partyId);
}
