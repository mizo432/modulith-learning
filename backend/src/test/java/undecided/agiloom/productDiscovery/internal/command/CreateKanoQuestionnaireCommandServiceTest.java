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
import undecided.agiloom.productDiscovery.internal.KanoEvaluationRepository;
import undecided.agiloom.productDiscovery.internal.RequestRepository;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.agiloom.productDiscovery.spi.KanoQuestionnaireCreated;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("CreateKanoQuestionnaireCommandServiceのテスト")
class CreateKanoQuestionnaireCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 9, 17, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  private static final String FUNCTIONAL_QUESTION = "バックログをCSVで出力できたら、どう感じますか？";
  private static final String NON_FUNCTIONAL_QUESTION = "バックログをCSVで出力できなかったら、どう感じますか？";

  @Mock private KanoEvaluationRepository kanoEvaluationRepository;
  @Mock private RequestRepository requestRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private CreateKanoQuestionnaireCommandService service;
  private SnowflakeId kanoEvaluationId;
  private SnowflakeId requestId;

  @BeforeEach
  void setUp() {
    kanoEvaluationId = SnowflakeId.of(857L);
    requestId = SnowflakeId.of(848L);
    service =
        new CreateKanoQuestionnaireCommandService(
            kanoEvaluationRepository,
            requestRepository,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private CreateKanoQuestionnaireCommand.CreateKanoQuestionnaireCommandBuilder validCommand() {
    return CreateKanoQuestionnaireCommand.builder()
        .requestId(requestId)
        .functionalQuestion(FUNCTIONAL_QUESTION)
        .nonFunctionalQuestion(NON_FUNCTIONAL_QUESTION);
  }

  private CreateKanoQuestionnaireCommand fullCommand() {
    return validCommand().questionId("Q-001").build();
  }

  private void stubSave() {
    when(requestRepository.existsById(requestId)).thenReturn(true);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(kanoEvaluationId);
    when(kanoEvaluationRepository.save(any(KanoEvaluation.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private KanoEvaluation capturedSaved() {
    ArgumentCaptor<KanoEvaluation> captor = ArgumentCaptor.forClass(KanoEvaluation.class);
    verify(kanoEvaluationRepository).save(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("Kano質問票を作成したとき、全項目が保存され回答数と分類は未設定でIDが返る")
  void shouldSaveKanoEvaluationWithAllFields() {
    stubSave();

    SnowflakeId result = service.execute(fullCommand());

    assertThat(result).isEqualTo(kanoEvaluationId);
    KanoEvaluation saved = capturedSaved();
    assertThat(saved.getId()).isEqualTo(kanoEvaluationId);
    assertThat(saved.getRequestId()).isEqualTo(requestId);
    assertThat(saved.getQuestionId()).isEqualTo("Q-001");
    assertThat(saved.getFunctionalQuestion()).isEqualTo(FUNCTIONAL_QUESTION);
    assertThat(saved.getNonFunctionalQuestion()).isEqualTo(NON_FUNCTIONAL_QUESTION);
    assertThat(saved.getResponseCount()).isNull();
    assertThat(saved.getClassification()).isNull();
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("質問IDを省略したとき、質問IDはnullで保存される")
  void shouldSaveWithoutQuestionId() {
    stubSave();

    service.execute(validCommand().build());

    assertThat(capturedSaved().getQuestionId()).isNull();
  }

  @Test
  @DisplayName("質問IDが空白のとき、nullとして保存される")
  void shouldSaveBlankQuestionIdAsNull() {
    stubSave();

    service.execute(validCommand().questionId("  ").build());

    assertThat(capturedSaved().getQuestionId()).isNull();
  }

  @Test
  @DisplayName("Kano質問票を作成したとき、KanoQuestionnaireCreatedイベントが発行される")
  void shouldPublishKanoQuestionnaireCreatedEvent() {
    stubSave();

    service.execute(fullCommand());

    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue())
        .isInstanceOfSatisfying(
            KanoQuestionnaireCreated.class,
            event -> {
              assertThat(event.kanoEvaluationId()).isEqualTo(kanoEvaluationId);
              assertThat(event.requestId()).isEqualTo(requestId);
              assertThat(event.questionId()).isEqualTo("Q-001");
              assertThat(event.functionalQuestion()).isEqualTo(FUNCTIONAL_QUESTION);
              assertThat(event.nonFunctionalQuestion()).isEqualTo(NON_FUNCTIONAL_QUESTION);
              assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
            });
  }

  @Test
  @DisplayName("要望が存在しないとき、EntityNotFoundExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenRequestNotFound() {
    when(requestRepository.existsById(requestId)).thenReturn(false);
    CreateKanoQuestionnaireCommand command = fullCommand();

    assertThatThrownBy(() -> service.execute(command)).isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(kanoEvaluationRepository, eventPublisher);
  }

  @Test
  @DisplayName("要望IDがnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenRequestIdIsNull() {
    // Lombok の @NonNull により builder では null を渡せないため、引数なしコンストラクタで組み立てる
    CreateKanoQuestionnaireCommand command = new CreateKanoQuestionnaireCommand();
    command.setFunctionalQuestion(FUNCTIONAL_QUESTION);
    command.setNonFunctionalQuestion(NON_FUNCTIONAL_QUESTION);

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(requestRepository, kanoEvaluationRepository, eventPublisher);
  }

  @Test
  @DisplayName("機能的質問がnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenFunctionalQuestionIsNull() {
    CreateKanoQuestionnaireCommand command = new CreateKanoQuestionnaireCommand();
    command.setRequestId(requestId);
    command.setNonFunctionalQuestion(NON_FUNCTIONAL_QUESTION);

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(kanoEvaluationRepository, eventPublisher);
  }

  @Test
  @DisplayName("機能的質問が空白のとき、IllegalArgumentExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenFunctionalQuestionIsBlank() {
    CreateKanoQuestionnaireCommand command = validCommand().functionalQuestion(" ").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(kanoEvaluationRepository, eventPublisher);
  }

  @Test
  @DisplayName("非機能的質問がnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenNonFunctionalQuestionIsNull() {
    CreateKanoQuestionnaireCommand command = new CreateKanoQuestionnaireCommand();
    command.setRequestId(requestId);
    command.setFunctionalQuestion(FUNCTIONAL_QUESTION);

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(kanoEvaluationRepository, eventPublisher);
  }

  @Test
  @DisplayName("非機能的質問が空文字のとき、IllegalArgumentExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenNonFunctionalQuestionIsEmpty() {
    CreateKanoQuestionnaireCommand command = validCommand().nonFunctionalQuestion("").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(kanoEvaluationRepository, eventPublisher);
  }

  @Test
  @DisplayName("質問が長文でも、上限なく保存される")
  void shouldAcceptLongQuestions() {
    stubSave();
    String longText = "あ".repeat(5000);

    service.execute(
        validCommand().functionalQuestion(longText).nonFunctionalQuestion(longText).build());

    KanoEvaluation saved = capturedSaved();
    assertThat(saved.getFunctionalQuestion()).hasSize(5000);
    assertThat(saved.getNonFunctionalQuestion()).hasSize(5000);
  }

  @Test
  @DisplayName("質問IDがちょうど50文字のとき、作成できる")
  void shouldAcceptQuestionIdAtMaxLength() {
    stubSave();

    service.execute(
        validCommand().questionId("Q".repeat(KanoEvaluation.QUESTION_ID_MAX_LENGTH)).build());

    assertThat(capturedSaved().getQuestionId()).hasSize(KanoEvaluation.QUESTION_ID_MAX_LENGTH);
  }

  @Test
  @DisplayName("質問IDが50文字を超えるとき、IllegalArgumentExceptionとなり保存されない")
  void shouldThrowWhenQuestionIdTooLong() {
    CreateKanoQuestionnaireCommand command =
        validCommand().questionId("Q".repeat(KanoEvaluation.QUESTION_ID_MAX_LENGTH + 1)).build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(kanoEvaluationRepository, eventPublisher);
  }
}
