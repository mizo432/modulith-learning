package undecided.association.relationshipMgmt.spi.party.person.dto;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;
import org.jspecify.annotations.Nullable;
import undecided.association.relationshipMgmt.spi.party.person.DateOfBirth;
import undecided.association.relationshipMgmt.spi.party.person.DateOfDie;
import undecided.association.relationshipMgmt.spi.party.person.LegalName;

/**
 * 個人新規作成のためのDTOクラスです。
 *
 * <p>このクラスは、個人（Person）を新規作成するために必要な情報を格納します。
 * パーティーコード、法的名前、生年月日、死亡日を含みます。
 */
@Getter
@RequiredArgsConstructor
@ToString
public class PersonDto {

  /**
   * パーティーのコード（一意制約）。
   *
   * <p>このコードはパーティーを一意に識別するために使用されます。
   */
  private final String code;

  /**
   * 法的名前。
   *
   * <p>個人の本名（姓と名）を保持します。
   */
  private final LegalName legalName;

  /**
   * 生年月日。
   */
  private final DateOfBirth dateOfBirth;

  /**
   * 死亡日。
   *
   * <p>生存中の場合は {@code null} を許容します。
   */
  private final @Nullable DateOfDie dateOfDie;
}
