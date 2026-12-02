package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.productDiscovery.internal.command.CreatePersonaCommand;
import undecided.agiloom.productDiscovery.internal.command.CreatePersonaCommandService;
import undecided.agiloom.productDiscovery.internal.query.PersonaQueryService;
import undecided.agiloom.productDiscovery.spi.Persona;
import undecided.agiloom.productDiscovery.spi.PersonaCreated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, PersonaMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("ペルソナ作成の統合テスト")
class PersonaMediumTest {

  static final List<PersonaCreated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    PersonaCreatedRecorder personaCreatedRecorder() {
      return new PersonaCreatedRecorder();
    }
  }

  static class PersonaCreatedRecorder {
    @EventListener
    void on(PersonaCreated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private CreatePersonaCommandService createPersonaCommandService;
  @Autowired private PersonaQueryService personaQueryService;
  @Autowired private PersonaRepository personaRepository;

  @BeforeEach
  void setUp() {
    personaRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  @Test
  @DisplayName("ペルソナを作成したとき、DBに保存され一覧と詳細で参照できる")
  void shouldPersistAndFindPersona() {
    SnowflakeId id =
        createPersonaCommandService.execute(
            CreatePersonaCommand.builder()
                .name("開発リーダー像")
                .userProfile("開発チームのリーダー")
                .needs("要求の全体像を把握したい")
                .usageContext("週次で確認する")
                .assumptions("開発経験が豊富")
                .rationale("インタビューに基づく")
                .build());

    Persona found = personaQueryService.findById(id).orElseThrow();
    assertThat(found.getName()).isEqualTo("開発リーダー像");
    assertThat(found.getUserProfile()).isEqualTo("開発チームのリーダー");
    assertThat(found.getNeeds()).isEqualTo("要求の全体像を把握したい");
    assertThat(found.getUsageContext()).isEqualTo("週次で確認する");
    assertThat(found.getAssumptions()).isEqualTo("開発経験が豊富");
    assertThat(found.getRationale()).isEqualTo("インタビューに基づく");
    assertThat(found.getCreatedAt()).isNotNull();

    assertThat(personaQueryService.findAll(PageRequest.of(0, 20, Sort.by("createdAt").descending())))
        .extracting(Persona::getId)
        .contains(id);
  }

  @Test
  @DisplayName("ペルソナを作成したとき、PersonaCreatedイベントが発行される")
  void shouldPublishPersonaCreatedEvent() {
    SnowflakeId id =
        createPersonaCommandService.execute(
            CreatePersonaCommand.builder().name("イベント確認用").userProfile("像").build());

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).personaId()).isEqualTo(id);
    assertThat(RECORDED_EVENTS.get(0).name()).isEqualTo("イベント確認用");
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }
}
