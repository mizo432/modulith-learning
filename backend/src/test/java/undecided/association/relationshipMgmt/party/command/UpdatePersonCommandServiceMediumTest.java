package undecided.association.relationshipMgmt.party.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.mizo432.shared.exception.NotFoundBusinessException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import undecided.TestcontainersConfiguration;
import undecided.association.relationshipMgmt.party.repository.PersonRepository;
import undecided.association.relationshipMgmt.spi.party.PartyTypeCode;
import undecided.association.relationshipMgmt.spi.party.person.DateOfBirth;
import undecided.association.relationshipMgmt.spi.party.person.DateOfDie;
import undecided.association.relationshipMgmt.spi.party.person.LegalName;
import undecided.association.relationshipMgmt.spi.party.person.Person;
import undecided.association.relationshipMgmt.spi.party.person.dto.PersonDto;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("UpdatePersonCommandServiceの統合テスト")
class UpdatePersonCommandServiceMediumTest {

  @Autowired private UpdatePersonCommandService service;

  @Autowired private PersonRepository repository;

  private final SnowflakeId partyId = SnowflakeId.of(900001L);

  @BeforeEach
  void setUp() {
    repository.deleteAll();
    repository.save(
        Person.create(
            partyId,
            PartyTypeCode.PERSON,
            "PERSON001",
            LocalDateTime.of(2026, 1, 1, 0, 0),
            LegalName.of("山田", "太郎"),
            DateOfBirth.of(LocalDate.of(1990, 4, 1)),
            null));
  }

  @Test
  @DisplayName("登録済みのPersonを更新すると、データベースに反映されること")
  void shouldUpdatePersonInDatabase() {
    PersonDto dto =
        new PersonDto(
            "PERSON001",
            LegalName.of("佐藤", "花子"),
            DateOfBirth.of(LocalDate.of(1992, 5, 2)),
            DateOfDie.of(LocalDate.of(2025, 3, 3)));

    service.update(partyId, dto);

    Person updated = repository.findById(partyId).orElseThrow();
    assertThat(updated.getLegalName()).isEqualTo(LegalName.of("佐藤", "花子"));
    assertThat(updated.getDateOfBirth()).isEqualTo(DateOfBirth.of(LocalDate.of(1992, 5, 2)));
    assertThat(updated.getDateOfDie()).isEqualTo(DateOfDie.of(LocalDate.of(2025, 3, 3)));
    assertThat(updated.getCode()).isEqualTo("PERSON001");
  }

  @Test
  @DisplayName("対象のPersonが存在しない場合、NotFoundBusinessExceptionをスローすること")
  void shouldThrowWhenPersonNotFound() {
    PersonDto dto =
        new PersonDto(
            "PERSON999",
            LegalName.of("佐藤", "花子"),
            DateOfBirth.of(LocalDate.of(1992, 5, 2)),
            null);
    assertThatThrownBy(() -> service.update(SnowflakeId.of(999999999L), dto))
        .isInstanceOf(NotFoundBusinessException.class);
  }

  @Test
  @DisplayName("DTOがnullの場合、IllegalArgumentExceptionをスローし、データは変更されないこと")
  void shouldThrowWhenDtoIsNull() {
    assertThatThrownBy(() -> service.update(partyId, null))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("PersonDtoはnullであってはいけません");
    Person unchanged = repository.findById(partyId).orElseThrow();
    assertThat(unchanged.getLegalName()).isEqualTo(LegalName.of("山田", "太郎"));
  }
}
