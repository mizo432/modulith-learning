package undecided.association.relationshipMgmt.spi.party.person.dto;


/**
 * 個人新規作成のコマンドインターフェースです。
 *
 * <p>このインターフェースは、個人（Person）を新規作成するために使用されます。
 */
public interface CreatePersonCommand {

  /**
   * 個人を新規作成します。
   *
   * @param personDto 個人情報のDTO。code、legalName、dateOfBirth、dateOfDieを含みます。
   */
  void create(PersonDto personDto);
}
