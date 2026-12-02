package undecided.agiloom.productDiscovery.internal.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import undecided.agiloom.productDiscovery.internal.PersonaRepository;
import undecided.agiloom.productDiscovery.spi.Persona;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("PersonaQueryServiceのテスト")
class PersonaQueryServiceTest {

  @Mock private PersonaRepository personaRepository;

  private PersonaQueryService service;

  @BeforeEach
  void setUp() {
    service = new PersonaQueryService(personaRepository);
  }

  private Persona persona(long id, String name, LocalDateTime createdAt) {
    return Persona.builder()
        .id(SnowflakeId.of(id))
        .name(name)
        .userProfile("像")
        .createdAt(createdAt)
        .updatedAt(createdAt)
        .build();
  }

  @Test
  @DisplayName("ペルソナ一覧を取得したとき、リポジトリの順序のまま返る")
  void shouldReturnPersonasInRepositoryOrder() {
    Persona newer = persona(2L, "新しいペルソナ", LocalDateTime.of(2026, 12, 2, 10, 0));
    Persona older = persona(1L, "古いペルソナ", LocalDateTime.of(2026, 12, 1, 10, 0));
    Pageable pageable = PageRequest.of(0, 20, Sort.by("createdAt").descending());
    when(personaRepository.findAll(pageable))
        .thenReturn(new PageImpl<>(List.of(newer, older), pageable, 2));

    List<Persona> result = service.findAll(pageable);

    assertThat(result).containsExactly(newer, older);
  }

  @Test
  @DisplayName("IDでペルソナを取得したとき、該当ペルソナが返る")
  void shouldReturnPersonaById() {
    Persona persona = persona(1L, "ペルソナ", LocalDateTime.of(2026, 12, 1, 10, 0));
    when(personaRepository.findById(SnowflakeId.of(1L))).thenReturn(Optional.of(persona));

    Optional<Persona> result = service.findById(SnowflakeId.of(1L));

    assertThat(result).contains(persona);
  }

  @Test
  @DisplayName("存在しないIDで取得したとき、空が返る")
  void shouldReturnEmptyForUnknownId() {
    when(personaRepository.findById(SnowflakeId.of(999L))).thenReturn(Optional.empty());

    Optional<Persona> result = service.findById(SnowflakeId.of(999L));

    assertThat(result).isEmpty();
  }
}
