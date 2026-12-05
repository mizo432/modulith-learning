package undecided.association.relationshipMgmt.party.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.junit.jupiter.api.Tag;
import undecided.TestcontainersConfiguration;
import undecided.association.relationshipMgmt.party.repository.PersonRepository;
import undecided.association.relationshipMgmt.spi.party.PartyTypeCode;
import undecided.association.relationshipMgmt.spi.party.person.DateOfBirth;
import undecided.association.relationshipMgmt.spi.party.person.LegalName;
import undecided.association.relationshipMgmt.spi.party.person.Person;
import undecided.association.relationshipMgmt.spi.party.person.dto.PersonDto;

@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("CreatePersonCommandServiceの統合テスト")
class CreatePersonCommandServiceMediumTest {

  @Autowired private CreatePersonCommandService service;

  @Autowired private PersonRepository repository;

  @BeforeEach
  void setUp() {
    repository.deleteAll();
  }

  @Test
  @DisplayName("有効なDTOが渡された場合、Personがデータベースに保存されること")
  void shouldSavePersonToDatabase() {
    PersonDto dto =
        new PersonDto(
            "PERSON001", LegalName.of("山田", "太郎"), DateOfBirth.of(LocalDate.of(1990, 4, 1)), null);

    service.create(dto);

    List<Person> saved = repository.findAll();
    assertThat(saved).hasSize(1);
    Person savedEntity = saved.get(0);
    assertThat(savedEntity.getPartyId()).isNotNull();
    assertThat(savedEntity.getPartyTypeCode()).isEqualTo(PartyTypeCode.PERSON);
    assertThat(savedEntity.getCode()).isEqualTo("PERSON001");
    assertThat(savedEntity.getLegalName()).isEqualTo(LegalName.of("山田", "太郎"));
    assertThat(savedEntity.getDateOfBirth()).isEqualTo(DateOfBirth.of(LocalDate.of(1990, 4, 1)));
    assertThat(savedEntity.getValidFrom()).isNotNull();
    assertThat(savedEntity.getValidTo()).isNull();
  }

  @Test
  @DisplayName("DTOがnullの場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowExceptionWhenDtoIsNull() {
    assertThatThrownBy(() -> service.create(null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("PersonDtoはnullであってはいけません");
    assertThat(repository.findAll()).isEmpty();
  }

  @Test
  @DisplayName("legalNameがnullの場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowExceptionWhenLegalNameIsNull() {
    PersonDto dto = new PersonDto("PERSON001", null, DateOfBirth.of(LocalDate.of(1990, 4, 1)), null);
    assertThatThrownBy(() -> service.create(dto))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("legalNameは必須です");
    assertThat(repository.findAll()).isEmpty();
  }
}
