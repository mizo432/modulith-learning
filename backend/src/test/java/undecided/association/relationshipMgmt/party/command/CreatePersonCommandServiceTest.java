package undecided.association.relationshipMgmt.party.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.association.relationshipMgmt.party.repository.PersonRepository;
import undecided.association.relationshipMgmt.spi.party.PartyTypeCode;
import undecided.association.relationshipMgmt.spi.party.person.DateOfBirth;
import undecided.association.relationshipMgmt.spi.party.person.LegalName;
import undecided.association.relationshipMgmt.spi.party.person.Person;
import undecided.association.relationshipMgmt.spi.party.person.dto.PersonDto;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@ExtendWith(MockitoExtension.class)
@DisplayName("CreatePersonCommandServiceの単体テスト")
class CreatePersonCommandServiceTest {

  @Mock private PersonRepository personRepository;

  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;

  private CreatePersonCommandService service;

  @BeforeEach
  void setUp() {
    Clock clock =
        Clock.fixed(Instant.parse("2026-12-05T00:00:00Z"), ZoneId.of("Asia/Tokyo"));
    service = new CreatePersonCommandService(personRepository, snowflakeIdGenerator, clock);
  }

  @Test
  @DisplayName("有効なDTOが渡された場合、Personが生成されて保存されること")
  void shouldCreateAndSavePerson() {
    when(snowflakeIdGenerator.nextId()).thenReturn(123456789L);
    PersonDto dto =
        new PersonDto(
            "PERSON001", LegalName.of("山田", "太郎"), DateOfBirth.of(LocalDate.of(1990, 4, 1)), null);

    service.create(dto);

    ArgumentCaptor<Person> captor = ArgumentCaptor.forClass(Person.class);
    verify(personRepository).save(captor.capture());
    Person saved = captor.getValue();
    assertThat(saved.getPartyId()).isEqualTo(SnowflakeId.of(123456789L));
    assertThat(saved.getPartyTypeCode()).isEqualTo(PartyTypeCode.PERSON);
    assertThat(saved.getCode()).isEqualTo("PERSON001");
    assertThat(saved.getValidFrom()).isEqualTo(LocalDateTime.of(2026, 12, 5, 9, 0));
    assertThat(saved.getValidTo()).isNull();
    assertThat(saved.getLegalName()).isEqualTo(LegalName.of("山田", "太郎"));
    assertThat(saved.getDateOfBirth()).isEqualTo(DateOfBirth.of(LocalDate.of(1990, 4, 1)));
    assertThat(saved.getDateOfDie()).isNull();
  }

  @Test
  @DisplayName("DTOがnullの場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenDtoIsNull() {
    assertThatThrownBy(() -> service.create(null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("PersonDtoはnullであってはいけません");
  }

  @Test
  @DisplayName("legalNameがnullの場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenLegalNameIsNull() {
    PersonDto dto = new PersonDto("PERSON001", null, DateOfBirth.of(LocalDate.of(1990, 4, 1)), null);
    assertThatThrownBy(() -> service.create(dto))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("legalNameは必須です");
  }

  @Test
  @DisplayName("codeが空の場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenCodeIsEmpty() {
    PersonDto dto =
        new PersonDto("", LegalName.of("山田", "太郎"), DateOfBirth.of(LocalDate.of(1990, 4, 1)), null);
    assertThatThrownBy(() -> service.create(dto))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("codeは必須です");
  }

  @Test
  @DisplayName("dateOfBirthがnullの場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenDateOfBirthIsNull() {
    PersonDto dto = new PersonDto("PERSON001", LegalName.of("山田", "太郎"), null, null);
    assertThatThrownBy(() -> service.create(dto))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("dateOfBirthは必須です");
  }
}
