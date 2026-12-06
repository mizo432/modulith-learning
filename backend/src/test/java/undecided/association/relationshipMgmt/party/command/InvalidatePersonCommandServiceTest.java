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
import undecided.association.relationshipMgmt.spi.party.person.LegalName;
import undecided.association.relationshipMgmt.spi.party.person.Person;
import undecided.supporting.snowflake.SnowflakeId;

@ExtendWith(MockitoExtension.class)
@DisplayName("InvalidatePersonCommandServiceの単体テスト")
class InvalidatePersonCommandServiceTest {

  @Mock private PersonRepository personRepository;

  private InvalidatePersonCommandService service;

  private final SnowflakeId partyId = SnowflakeId.of(2002L);

  private final Clock clock =
      Clock.fixed(Instant.parse("2026-12-06T10:30:00Z"), ZoneId.of("UTC"));

  @BeforeEach
  void setUp() {
    service = new InvalidatePersonCommandService(personRepository, clock);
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

  @Test
  @DisplayName("有効な個人を無効化すると、有効終了日に現在日時が設定されて保存されること")
  void shouldInvalidatePerson() {
    when(personRepository.findById(partyId)).thenReturn(Optional.of(existingPerson()));

    service.invalidate(partyId);

    ArgumentCaptor<Person> captor = ArgumentCaptor.forClass(Person.class);
    verify(personRepository).save(captor.capture());
    assertThat(captor.getValue().getValidTo()).isEqualTo(LocalDateTime.of(2026, 12, 6, 10, 30));
  }

  @Test
  @DisplayName("partyIdがnullの場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenPartyIdIsNull() {
    assertThatThrownBy(() -> service.invalidate(null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("partyIdは必須です");
  }

  @Test
  @DisplayName("対象のPersonが存在しない場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenPersonNotFound() {
    when(personRepository.findById(partyId)).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.invalidate(partyId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("指定されたPersonが存在しません");
  }

  @Test
  @DisplayName("既に無効化されている場合、IllegalStateExceptionをスローすること")
  void shouldThrowWhenPersonAlreadyInvalidated() {
    Person person = existingPerson();
    person.invalidate(LocalDateTime.of(2026, 12, 1, 0, 0));
    when(personRepository.findById(partyId)).thenReturn(Optional.of(person));
    assertThatThrownBy(() -> service.invalidate(partyId))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("既に無効化されています");
  }
}
