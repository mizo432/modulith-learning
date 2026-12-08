package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityNotFoundException;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.productDiscovery.internal.command.CreatePersonaCommand;
import undecided.agiloom.productDiscovery.internal.command.CreatePersonaCommandService;
import undecided.agiloom.productDiscovery.internal.command.CreateUserJourneyCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateUserJourneyCommandService;
import undecided.agiloom.productDiscovery.internal.query.UserJourneyQueryService;
import undecided.agiloom.productDiscovery.spi.UserJourney;
import undecided.agiloom.productDiscovery.spi.UserJourneyCreated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, UserJourneyMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("ユーザージャーニー作成の統合テスト")
class UserJourneyMediumTest {

  static final List<UserJourneyCreated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    UserJourneyCreatedRecorder userJourneyCreatedRecorder() {
      return new UserJourneyCreatedRecorder();
    }
  }

  static class UserJourneyCreatedRecorder {
    @EventListener
    void on(UserJourneyCreated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private CreateUserJourneyCommandService createUserJourneyCommandService;
  @Autowired private CreatePersonaCommandService createPersonaCommandService;
  @Autowired private UserJourneyQueryService userJourneyQueryService;
  @Autowired private UserJourneyRepository userJourneyRepository;

  private SnowflakeId personaId;

  @BeforeEach
  void setUp() {
    userJourneyRepository.deleteAll();
    RECORDED_EVENTS.clear();
    personaId =
        createPersonaCommandService.execute(
            CreatePersonaCommand.builder().name("忙しいPO").userProfile("週次報告を担当するPO").build());
  }

  private CreateUserJourneyCommand command() {
    return CreateUserJourneyCommand.builder()
        .personaId(personaId)
        .title("週次報告を作成する")
        .scene("金曜日の夕方")
        .action("バックログを表計算ソフトに転記する")
        .problem("転記に毎週1時間かかる")
        .emotion("面倒だと感じる")
        .opportunity("CSV出力で転記を不要にする")
        .build();
  }

  @Test
  @DisplayName("ユーザージャーニーを作成したとき、DBに保存され参照できる")
  void shouldPersistAndFindUserJourney() {
    SnowflakeId id = createUserJourneyCommandService.execute(command());

    UserJourney found = userJourneyQueryService.findById(id).orElseThrow();
    assertThat(found.getPersonaId()).isEqualTo(personaId);
    assertThat(found.getTitle()).isEqualTo("週次報告を作成する");
    assertThat(found.getScene()).isEqualTo("金曜日の夕方");
    assertThat(found.getAction()).isEqualTo("バックログを表計算ソフトに転記する");
    assertThat(found.getProblem()).isEqualTo("転記に毎週1時間かかる");
    assertThat(found.getEmotion()).isEqualTo("面倒だと感じる");
    assertThat(found.getOpportunity()).isEqualTo("CSV出力で転記を不要にする");
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isNotNull();
  }

  @Test
  @DisplayName("ユーザージャーニーを作成したとき、UserJourneyCreatedイベントが発行される")
  void shouldPublishUserJourneyCreatedEvent() {
    SnowflakeId id = createUserJourneyCommandService.execute(command());

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).userJourneyId()).isEqualTo(id);
    assertThat(RECORDED_EVENTS.get(0).personaId()).isEqualTo(personaId);
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("1つのペルソナに複数のユーザージャーニーを作成できる")
  void shouldCreateMultipleUserJourneysForOnePersona() {
    createUserJourneyCommandService.execute(command());
    createUserJourneyCommandService.execute(command());

    assertThat(userJourneyRepository.count()).isEqualTo(2L);
  }

  @Test
  @DisplayName("存在しないペルソナを指定したとき、EntityNotFoundExceptionとなり保存されない")
  void shouldThrowWhenPersonaNotFound() {
    CreateUserJourneyCommand command = command();
    command.setPersonaId(SnowflakeId.of(999_999L));

    assertThatThrownBy(() -> createUserJourneyCommandService.execute(command))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(userJourneyRepository.count()).isZero();
  }
}
