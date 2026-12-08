package undecided.agiloom.productDiscovery.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.productDiscovery.internal.PersonaRepository;
import undecided.agiloom.productDiscovery.internal.UserJourneyRepository;
import undecided.agiloom.productDiscovery.spi.UserJourney;
import undecided.agiloom.productDiscovery.spi.UserJourneyCreated;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("CreateUserJourneyCommandServiceのテスト")
class CreateUserJourneyCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 9, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private UserJourneyRepository userJourneyRepository;
  @Mock private PersonaRepository personaRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private CreateUserJourneyCommandService service;
  private SnowflakeId userJourneyId;
  private SnowflakeId personaId;

  @BeforeEach
  void setUp() {
    userJourneyId = SnowflakeId.of(854L);
    personaId = SnowflakeId.of(852L);
    service =
        new CreateUserJourneyCommandService(
            userJourneyRepository,
            personaRepository,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private CreateUserJourneyCommand.CreateUserJourneyCommandBuilder validCommand() {
    return CreateUserJourneyCommand.builder()
        .personaId(personaId)
        .title("週次報告を作成する")
        .action("バックログを表計算ソフトに転記する")
        .problem("転記に毎週1時間かかる");
  }

  private CreateUserJourneyCommand fullCommand() {
    return validCommand()
        .scene("金曜日の夕方")
        .emotion("面倒だと感じる")
        .opportunity("CSV出力で転記を不要にする")
        .build();
  }

  private void stubSave() {
    when(personaRepository.existsById(personaId)).thenReturn(true);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(userJourneyId);
    when(userJourneyRepository.save(any(UserJourney.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private UserJourney capturedSaved() {
    ArgumentCaptor<UserJourney> captor = ArgumentCaptor.forClass(UserJourney.class);
    verify(userJourneyRepository).save(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("ユーザージャーニーを作成したとき、全項目が保存されIDが返る")
  void shouldSaveUserJourneyWithAllFields() {
    stubSave();

    SnowflakeId result = service.execute(fullCommand());

    assertThat(result).isEqualTo(userJourneyId);
    UserJourney saved = capturedSaved();
    assertThat(saved.getId()).isEqualTo(userJourneyId);
    assertThat(saved.getPersonaId()).isEqualTo(personaId);
    assertThat(saved.getTitle()).isEqualTo("週次報告を作成する");
    assertThat(saved.getScene()).isEqualTo("金曜日の夕方");
    assertThat(saved.getAction()).isEqualTo("バックログを表計算ソフトに転記する");
    assertThat(saved.getProblem()).isEqualTo("転記に毎週1時間かかる");
    assertThat(saved.getEmotion()).isEqualTo("面倒だと感じる");
    assertThat(saved.getOpportunity()).isEqualTo("CSV出力で転記を不要にする");
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("任意項目を省略したとき、場面・感情・機会はnullで保存される")
  void shouldSaveUserJourneyWithoutOptionalFields() {
    stubSave();

    service.execute(validCommand().build());

    UserJourney saved = capturedSaved();
    assertThat(saved.getScene()).isNull();
    assertThat(saved.getEmotion()).isNull();
    assertThat(saved.getOpportunity()).isNull();
  }

  @Test
  @DisplayName("任意項目が空白のとき、nullとして保存される")
  void shouldSaveBlankOptionalFieldsAsNull() {
    stubSave();

    service.execute(validCommand().scene(" ").emotion("").opportunity("  ").build());

    UserJourney saved = capturedSaved();
    assertThat(saved.getScene()).isNull();
    assertThat(saved.getEmotion()).isNull();
    assertThat(saved.getOpportunity()).isNull();
  }

  @Test
  @DisplayName("ユーザージャーニーを作成したとき、UserJourneyCreatedイベントが発行される")
  void shouldPublishUserJourneyCreatedEvent() {
    stubSave();

    service.execute(fullCommand());

    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue())
        .isInstanceOfSatisfying(
            UserJourneyCreated.class,
            event -> {
              assertThat(event.userJourneyId()).isEqualTo(userJourneyId);
              assertThat(event.personaId()).isEqualTo(personaId);
              assertThat(event.title()).isEqualTo("週次報告を作成する");
              assertThat(event.scene()).isEqualTo("金曜日の夕方");
              assertThat(event.action()).isEqualTo("バックログを表計算ソフトに転記する");
              assertThat(event.problem()).isEqualTo("転記に毎週1時間かかる");
              assertThat(event.emotion()).isEqualTo("面倒だと感じる");
              assertThat(event.opportunity()).isEqualTo("CSV出力で転記を不要にする");
              assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
            });
  }

  @Test
  @DisplayName("ペルソナが存在しないとき、EntityNotFoundExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenPersonaNotFound() {
    when(personaRepository.existsById(personaId)).thenReturn(false);
    CreateUserJourneyCommand command = fullCommand();

    assertThatThrownBy(() -> service.execute(command)).isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(userJourneyRepository, eventPublisher);
  }

  @Test
  @DisplayName("ペルソナIDがnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenPersonaIdIsNull() {
    // Lombok の @NonNull により builder では null を渡せないため、引数なしコンストラクタで組み立てる
    CreateUserJourneyCommand command = new CreateUserJourneyCommand();
    command.setTitle("ジャーニー");
    command.setAction("行動");
    command.setProblem("課題");

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(personaRepository, userJourneyRepository, eventPublisher);
  }

  @Test
  @DisplayName("ジャーニー名が空のとき、IllegalArgumentExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenTitleIsEmpty() {
    CreateUserJourneyCommand command = validCommand().title("").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(userJourneyRepository, eventPublisher);
  }

  @Test
  @DisplayName("ジャーニー名がnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTitleIsNull() {
    CreateUserJourneyCommand command = new CreateUserJourneyCommand();
    command.setPersonaId(personaId);
    command.setAction("行動");
    command.setProblem("課題");

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("行動が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenActionIsBlank() {
    CreateUserJourneyCommand command = validCommand().action(" ").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(userJourneyRepository, eventPublisher);
  }

  @Test
  @DisplayName("行動がnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenActionIsNull() {
    CreateUserJourneyCommand command = new CreateUserJourneyCommand();
    command.setPersonaId(personaId);
    command.setTitle("ジャーニー");
    command.setProblem("課題");

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("課題が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenProblemIsBlank() {
    CreateUserJourneyCommand command = validCommand().problem("　 ").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(userJourneyRepository, eventPublisher);
  }

  @Test
  @DisplayName("課題がnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenProblemIsNull() {
    CreateUserJourneyCommand command = new CreateUserJourneyCommand();
    command.setPersonaId(personaId);
    command.setTitle("ジャーニー");
    command.setAction("行動");

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("各項目がちょうど最大文字数のとき、作成できる")
  void shouldAcceptFieldsAtMaxLength() {
    stubSave();

    service.execute(
        validCommand()
            .title("あ".repeat(UserJourney.TITLE_MAX_LENGTH))
            .scene("あ".repeat(UserJourney.SCENE_MAX_LENGTH))
            .action("あ".repeat(UserJourney.ACTION_MAX_LENGTH))
            .problem("あ".repeat(UserJourney.PROBLEM_MAX_LENGTH))
            .emotion("あ".repeat(UserJourney.EMOTION_MAX_LENGTH))
            .opportunity("あ".repeat(UserJourney.OPPORTUNITY_MAX_LENGTH))
            .build());

    UserJourney saved = capturedSaved();
    assertThat(saved.getTitle()).hasSize(200);
    assertThat(saved.getScene()).hasSize(200);
    assertThat(saved.getAction()).hasSize(1000);
    assertThat(saved.getProblem()).hasSize(1000);
    assertThat(saved.getEmotion()).hasSize(100);
    assertThat(saved.getOpportunity()).hasSize(1000);
  }

  @Test
  @DisplayName("ジャーニー名が200文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTitleTooLong() {
    CreateUserJourneyCommand command =
        validCommand().title("あ".repeat(UserJourney.TITLE_MAX_LENGTH + 1)).build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("場面が200文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenSceneTooLong() {
    CreateUserJourneyCommand command =
        validCommand().scene("あ".repeat(UserJourney.SCENE_MAX_LENGTH + 1)).build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("行動が1000文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenActionTooLong() {
    CreateUserJourneyCommand command =
        validCommand().action("あ".repeat(UserJourney.ACTION_MAX_LENGTH + 1)).build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("課題が1000文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenProblemTooLong() {
    CreateUserJourneyCommand command =
        validCommand().problem("あ".repeat(UserJourney.PROBLEM_MAX_LENGTH + 1)).build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("感情が100文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenEmotionTooLong() {
    CreateUserJourneyCommand command =
        validCommand().emotion("あ".repeat(UserJourney.EMOTION_MAX_LENGTH + 1)).build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("機会が1000文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenOpportunityTooLong() {
    CreateUserJourneyCommand command =
        validCommand().opportunity("あ".repeat(UserJourney.OPPORTUNITY_MAX_LENGTH + 1)).build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
