package undecided.association.relationshipMgmt.party.command;

import com.github.mizo432.shared.exception.NotFoundBusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.association.relationshipMgmt.party.repository.PersonRepository;
import undecided.association.relationshipMgmt.spi.party.person.Person;
import undecided.association.relationshipMgmt.spi.party.person.dto.PersonDto;
import undecided.association.relationshipMgmt.spi.party.person.dto.UpdatePersonCommand;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 個人更新のコマンドサービスです。
 *
 * <p>PersonDtoの内容で既存のPersonエンティティを更新し、データベースに保存します。
 * パーティーコード（code）は登録時の識別子のため更新対象外です。
 */
@RequiredArgsConstructor
@Service
public class UpdatePersonCommandService implements UpdatePersonCommand {

  private final PersonRepository personRepository;

  /**
   * 個人を更新します。
   *
   * @param partyId 更新対象のパーティID
   * @param personDto 個人情報のDTO。legalName、dateOfBirth、dateOfDieが更新対象です。
   * @throws IllegalArgumentException partyIdやDTOがnullの場合、または必須フィールドが未設定の場合
   * @throws NotFoundBusinessException 更新対象の個人が存在しない場合
   */
  @Override
  @Transactional
  public void update(SnowflakeId partyId, PersonDto personDto) {
    if (partyId == null) {
      throw new IllegalArgumentException("partyIdは必須です");
    }
    if (personDto == null) {
      throw new IllegalArgumentException("PersonDtoはnullであってはいけません");
    }
    if (personDto.getLegalName() == null || personDto.getLegalName().isEmpty()) {
      throw new IllegalArgumentException("legalNameは必須です");
    }
    if (personDto.getDateOfBirth() == null) {
      throw new IllegalArgumentException("dateOfBirthは必須です");
    }

    Person person =
        personRepository
            .findById(partyId)
            .orElseThrow(
                () ->
                    new NotFoundBusinessException(
                        "Person", "partyId", String.valueOf(partyId.value())));

    person.update(personDto.getLegalName(), personDto.getDateOfBirth(), personDto.getDateOfDie());
    personRepository.save(person);
  }
}
