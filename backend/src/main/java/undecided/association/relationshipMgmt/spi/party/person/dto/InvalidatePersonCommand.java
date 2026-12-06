package undecided.association.relationshipMgmt.spi.party.person.dto;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 個人無効化のコマンドインターフェースです。
 *
 * <p>このインターフェースは、個人（Person）を無効化するために使用されます。
 */
public interface InvalidatePersonCommand {

  /**
   * 個人を無効化します。
   *
   * @param partyId 無効化対象のパーティID
   */
  void invalidate(SnowflakeId partyId);
}
