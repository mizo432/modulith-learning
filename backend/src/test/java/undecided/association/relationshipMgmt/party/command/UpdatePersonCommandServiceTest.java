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
import java.util.Optional;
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
import undecided.association.relationshipMgmt.spi.party.person.DateOfDie;
import undecided.association.relationshipMgmt.spi.party.person.LegalName;
import undecided.association.relationshipMgmt.spi.party.person.Person;
import undecided.association.relationshipMgmt.spi.party.person.dto.PersonDto;
import undecided.supporting.snowflake.SnowflakeId;

@ExtendWith(MockitoExtension.class)
@DisplayName("UpdatePersonCommandServiceの単体テスト")
class UpdatePersonCommandServiceTest {

  @Mock private PersonRepository personRepository;

  private UpdatePersonCommandService service;

  private final SnowflakeId partyId = SnowflakeId.of(1001L);

  @BeforeEach
  void setUp() {
    Clock clock = Clock.fixed(Instant.parse("2026-12-06T00:00:00Z"), ZoneId.of("UTC"));
    service = new UpdatePersonCommandService(personRepository, clock);
  }

  private Person existingPerson() {
    return Person.create(
        partyId,
        PartyTypeCode.PERSON,
        "PERSON001",
        LocalDateTime.of(2026, 1, 1, 0, 0),
        LegalName.of("山田", "太郎"),
        DateOfBirth.of(LocalDate.of(1990, 4, 1)),
        null);
  }

  private PersonDto updateDto() {
    return new PersonDto(
        "PERSON001",
        LegalName.of("佐藤", "花子"),
        DateOfBirth.of(LocalDate.of(1992, 5, 2)),
        DateOfDie.of(LocalDate.of(2025, 3, 3)));
  }

  @Test
  @DisplayName("有効なDTOが渡された場合、Personが更新されて保存されること")
  void shouldUpdateAndSavePerson() {
    when(personRepository.findById(partyId)).thenReturn(Optional.of(existingPerson()));

    service.update(partyId, updateDto());

    ArgumentCaptor<Person> captor = ArgumentCaptor.forClass(Person.class);
    verify(personRepository).save(captor.capture());
    Person saved = captor.getValue();
    assertThat(saved.getPartyId()).isEqualTo(partyId);
    assertThat(saved.getCode()).isEqualTo("PERSON001");
    assertThat(saved.getLegalName()).isEqualTo(LegalName.of("佐藤", "花子"));
    assertThat(saved.getDateOfBirth()).isEqualTo(DateOfBirth.of(LocalDate.of(1992, 5, 2)));
    assertThat(saved.getDateOfDie()).isEqualTo(DateOfDie.of(LocalDate.of(2025, 3, 3)));
  }

  @Test
  @DisplayName("partyIdがnullの場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenPartyIdIsNull() {
    assertThatThrownBy(() -> service.update(null, updateDto()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("partyIdは必須です");
  }

  @Test
  @DisplayName("DTOがnullの場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenDtoIsNull() {
    assertThatThrownBy(() -> service.update(partyId, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("PersonDtoはnullであってはいけません");
  }

  @Test
  @DisplayName("legalNameがnullの場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenLegalNameIsNull() {
    PersonDto dto = new PersonDto("PERSON001", null, DateOfBirth.of(LocalDate.of(1990, 4, 1)), null);
    assertThatThrownBy(() -> service.update(partyId, dto))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("legalNameは必須です");
  }

  @Test
  @DisplayName("dateOfBirthがnullの場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenDateOfBirthIsNull() {
    PersonDto dto = new PersonDto("PERSON001", LegalName.of("山田", "太郎"), null, null);
    assertThatThrownBy(() -> service.update(partyId, dto))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("dateOfBirthは必須です");
  }

  @Test
  @DisplayName("無効化されたPersonの場合、IllegalStateExceptionをスローすること")
  void shouldThrowWhenPersonIsInvalidated() {
    Person person = existingPerson();
    person.invalidate(LocalDateTime.of(2026, 12, 1, 0, 0));
    when(personRepository.findById(partyId)).thenReturn(Optional.of(person));
    assertThatThrownBy(() -> service.update(partyId, updateDto()))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("無効化されたパーティーは更新できません");
  }

  @Test
  @DisplayName("対象のPersonが存在しない場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenPersonNotFound() {
    when(personRepository.findById(partyId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.update(partyId, updateDto()))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("指定されたPersonが存在しません");
  }
}
