package undecided.association.relationshipMgmt.party.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import undecided.association.relationshipMgmt.spi.party.person.LegalName;
import undecided.association.relationshipMgmt.spi.party.person.Person;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("InvalidatePersonCommandServiceの統合テスト")
class InvalidatePersonCommandServiceMediumTest {

  @Autowired private InvalidatePersonCommandService service;

  @Autowired private PersonRepository repository;

  private final SnowflakeId partyId = SnowflakeId.of(900202L);

  @BeforeEach
  void setUp() {
    repository.deleteAll();
    repository.save(
        Person.create(
            partyId,
            PartyTypeCode.PERSON,
            "PERSON804",
            LocalDateTime.of(2026, 1, 1, 0, 0),
            LegalName.of("山田", "太郎"),
            DateOfBirth.of(LocalDate.of(1990, 4, 1)),
            null));
  }

  @Test
  @DisplayName("登録済みのPersonを無効化すると、データベースに反映されること")
  void shouldInvalidatePersonInDatabase() {
    service.invalidate(partyId);

    Person reloaded = repository.findById(partyId).orElseThrow();
    assertThat(reloaded.getValidTo()).isNotNull();
  }

  @Test
  @DisplayName("対象のPersonが存在しない場合、IllegalArgumentExceptionをスローすること")
  void shouldThrowWhenPersonNotFound() {
    SnowflakeId unknownId = SnowflakeId.of(999998L);
    assertThatThrownBy(() -> service.invalidate(unknownId))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("指定されたPersonが存在しません");
  }
}
