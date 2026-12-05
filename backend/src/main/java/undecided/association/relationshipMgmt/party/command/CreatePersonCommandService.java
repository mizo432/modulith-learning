package undecided.association.relationshipMgmt.party.command;

import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.association.relationshipMgmt.party.repository.PersonRepository;
import undecided.association.relationshipMgmt.spi.party.person.dto.CreatePersonCommand;
import undecided.association.relationshipMgmt.spi.party.PartyTypeCode;
import undecided.association.relationshipMgmt.spi.party.person.Person;
import undecided.association.relationshipMgmt.spi.party.person.dto.PersonDto;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 個人新規作成のコマンドサービスです。
 *
 * <p>PersonDtoからPersonエンティティを作成し、データベースに保存します。
 */
@RequiredArgsConstructor
@Service
public class CreatePersonCommandService implements CreatePersonCommand {

  private final PersonRepository personRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final Clock clock;

  /**
   * 個人を新規作成します。
   *
   * <p>受け取ったDTOからPersonエンティティを作成し、リポジトリに保存します。
   *
   * @param personDto 個人情報のDTO。code、legalName、dateOfBirth、dateOfDieを含みます。
   * @throws IllegalArgumentException DTOがnullの場合、または必須フィールドが未設定の場合
   */
  @Override
  @Transactional
  public void create(PersonDto personDto) {
    if (personDto == null) {
      throw new IllegalArgumentException("PersonDtoはnullであってはいけません");
    }
    if (personDto.getLegalName() == null || personDto.getLegalName().isEmpty()) {
      throw new IllegalArgumentException("legalNameは必須です");
    }
    if (personDto.getCode() == null || personDto.getCode().isEmpty()) {
      throw new IllegalArgumentException("codeは必須です");
    }
    if (personDto.getDateOfBirth() == null) {
      throw new IllegalArgumentException("dateOfBirthは必須です");
    }

    Person person =
        Person.create(
            SnowflakeId.of(snowflakeIdGenerator.nextId()),
            PartyTypeCode.PERSON,
            personDto.getCode(),
            LocalDateTime.now(clock),
            personDto.getLegalName(),
            personDto.getDateOfBirth(),
            personDto.getDateOfDie());
    personRepository.save(person);
  }
}
