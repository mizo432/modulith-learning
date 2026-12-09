package undecided.agiloom.productDiscovery.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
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
import undecided.agiloom.productDiscovery.spi.KanoAnswer;
import undecided.agiloom.productDiscovery.spi.KanoClassification;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.agiloom.productDiscovery.spi.KanoEvaluationCompleted;
import undecided.agiloom.productDiscovery.spi.KanoResponse;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("ConductKanoEvaluationCommandServiceのテスト")
class ConductKanoEvaluationCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 9, 17, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 10, 9, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  private static final KanoResponse MUST_BE_RESPONSE =
      new KanoResponse(KanoAnswer.EXPECT, KanoAnswer.DISLIKE);
  private static final KanoResponse ATTRACTIVE_RESPONSE =
      new KanoResponse(KanoAnswer.LIKE, KanoAnswer.NEUTRAL);

  @Mock private KanoEvaluationRepository kanoEvaluationRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private ConductKanoEvaluationCommandService service;
  private SnowflakeId kanoEvaluationId;
  private SnowflakeId requestId;

  @BeforeEach
  void setUp() {
    kanoEvaluationId = SnowflakeId.of(857L);
    requestId = SnowflakeId.of(848L);
    service =
        new ConductKanoEvaluationCommandService(
            kanoEvaluationRepository, eventPublisher, FIXED_CLOCK);
  }

  private KanoEvaluation existingKanoEvaluation() {
    return KanoEvaluation.builder()
        .id(kanoEvaluationId)
        .requestId(requestId)
        .questionId("Q-001")
        .functionalQuestion("バックログをCSVで出力できたら、どう感じますか？")
        .nonFunctionalQuestion("バックログをCSVで出力できなかったら、どう感じますか？")
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .build();
  }

  private ConductKanoEvaluationCommand command(List<KanoResponse> responses) {
    return ConductKanoEvaluationCommand.builder()
        .kanoEvaluationId(kanoEvaluationId)
        .responses(responses)
        .build();
  }

  private void stubFindAndSave() {
    when(kanoEvaluationRepository.findById(kanoEvaluationId))
        .thenReturn(Optional.of(existingKanoEvaluation()));
    when(kanoEvaluationRepository.save(any(KanoEvaluation.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Test
  @DisplayName("Kano評価を実施したとき、分類と回答数が保存され更新日時が現在日時になりIDが返る")
  void shouldSaveClassificationAndResponseCount() {
    stubFindAndSave();

    SnowflakeId result =
        service.execute(command(List.of(MUST_BE_RESPONSE, MUST_BE_RESPONSE, ATTRACTIVE_RESPONSE)));

    assertThat(result).isEqualTo(kanoEvaluationId);
    ArgumentCaptor<KanoEvaluation> captor = ArgumentCaptor.forClass(KanoEvaluation.class);
    verify(kanoEvaluationRepository).save(captor.capture());
    KanoEvaluation saved = captor.getValue();
    assertThat(saved.getClassification()).isEqualTo(KanoClassification.MUST_BE);
    assertThat(saved.getResponseCount()).isEqualTo(3);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
  }

  @Test
  @DisplayName("Kano評価を実施したとき、KanoEvaluationCompletedイベントが発行される")
  void shouldPublishKanoEvaluationCompletedEvent() {
    stubFindAndSave();

    service.execute(command(List.of(ATTRACTIVE_RESPONSE)));

    ArgumentCaptor<KanoEvaluationCompleted> captor =
        ArgumentCaptor.forClass(KanoEvaluationCompleted.class);
    verify(eventPublisher).publishEvent(captor.capture());
    KanoEvaluationCompleted event = captor.getValue();
    assertThat(event.kanoEvaluationId()).isEqualTo(kanoEvaluationId);
    assertThat(event.requestId()).isEqualTo(requestId);
    assertThat(event.responseCount()).isEqualTo(1);
    assertThat(event.classification()).isEqualTo(KanoClassification.ATTRACTIVE);
    assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("Kano評価が存在しないとき、EntityNotFoundExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenKanoEvaluationNotFound() {
    when(kanoEvaluationRepository.findById(kanoEvaluationId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command(List.of(MUST_BE_RESPONSE))))
        .isInstanceOf(EntityNotFoundException.class);
    verify(kanoEvaluationRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("Kano評価IDが未指定のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenKanoEvaluationIdIsNull() {
    // Lombok の @NonNull により builder では null を渡せないため、引数なしコンストラクタで組み立てる
    ConductKanoEvaluationCommand command = new ConductKanoEvaluationCommand();
    command.setResponses(List.of(MUST_BE_RESPONSE));

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(kanoEvaluationRepository, eventPublisher);
  }

  @Test
  @DisplayName("回答が未指定のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenResponsesAreNull() {
    ConductKanoEvaluationCommand command = new ConductKanoEvaluationCommand();
    command.setKanoEvaluationId(kanoEvaluationId);

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(kanoEvaluationRepository, eventPublisher);
  }

  @Test
  @DisplayName("回答が空のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenResponsesAreEmpty() {
    assertThatThrownBy(() -> service.execute(command(List.of())))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(kanoEvaluationRepository, eventPublisher);
  }

  @Test
  @DisplayName("全回答が矛盾回答のとき、IllegalArgumentExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenAllResponsesAreQuestionable() {
    when(kanoEvaluationRepository.findById(kanoEvaluationId))
        .thenReturn(Optional.of(existingKanoEvaluation()));

    assertThatThrownBy(
            () ->
                service.execute(
                    command(List.of(new KanoResponse(KanoAnswer.LIKE, KanoAnswer.LIKE)))))
        .isInstanceOf(IllegalArgumentException.class);
    verify(kanoEvaluationRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }
}
