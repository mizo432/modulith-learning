package undecided.association.relationshipMgmt.spi.party.person.dto;

import undecided.supporting.snowflake.SnowflakeId;

/**
 * 個人更新のコマンドインターフェースです。
 *
 * <p>このインターフェースは、個人（Person）を更新するために使用されます。
 */
public interface UpdatePersonCommand {

  /**
   * 個人を更新します。
   *
   * @param partyId 更新対象のパーティID
   * @param personDto 個人情報のDTO。legalName、dateOfBirth、dateOfDieが更新対象です（codeは登録時の識別子のため更新対象外です）。
   */
  void update(SnowflakeId partyId, PersonDto personDto);
}
