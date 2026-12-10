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
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.productDiscovery.internal.ExperimentPlanRepository;
import undecided.agiloom.productDiscovery.spi.ExperimentPlan;
import undecided.agiloom.productDiscovery.spi.ExperimentPlanStatus;
import undecided.agiloom.productDiscovery.spi.ExperimentResultRecorded;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("RecordExperimentResultCommandServiceのテスト")
class RecordExperimentResultCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 10, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  private static final String TITLE = "要求分割の効果検証";
  private static final String PLAN_CONTENT = "目的: 手戻り削減の確認。方法: 2スプリントで比較。期間: 4週間";
  private static final String RESULT = "手戻り件数が12件から5件に減った";
  private static final String LEARNING = "見積もり前の分割は手戻り削減に効く";

  @Mock private ExperimentPlanRepository experimentPlanRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private RecordExperimentResultCommandService service;
  private SnowflakeId experimentPlanId;
  private SnowflakeId hypothesisId;

  @BeforeEach
  void setUp() {
    experimentPlanId = SnowflakeId.of(861L);
    hypothesisId = SnowflakeId.of(845L);
    service =
        new RecordExperimentResultCommandService(
            experimentPlanRepository, eventPublisher, FIXED_CLOCK);
  }

  private ExperimentPlan existing(ExperimentPlanStatus status) {
    return ExperimentPlan.builder()
        .id(experimentPlanId)
        .hypothesisId(hypothesisId)
        .title(TITLE)
        .planContent(PLAN_CONTENT)
        .status(status)
        .createdAt(CREATED_AT)
        .updatedAt(CREATED_AT)
        .build();
  }

  private RecordExperimentResultCommand.RecordExperimentResultCommandBuilder validCommand() {
    return RecordExperimentResultCommand.builder()
        .experimentPlanId(experimentPlanId)
        .result(RESULT)
        .learning(LEARNING);
  }

  private void stubFound(ExperimentPlan experimentPlan) {
    when(experimentPlanRepository.findById(experimentPlanId))
        .thenReturn(Optional.of(experimentPlan));
  }

  private void stubFoundAndSave(ExperimentPlanStatus status) {
    stubFound(existing(status));
    when(experimentPlanRepository.save(any(ExperimentPlan.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private ExperimentPlan capturedSaved() {
    ArgumentCaptor<ExperimentPlan> captor = ArgumentCaptor.forClass(ExperimentPlan.class);
    verify(experimentPlanRepository).save(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("下書きの実験計画に結果を記録したとき、結果と学びが保存され状態が完了となり更新日時が更新される")
  void shouldRecordResultAndCompleteDraft() {
    stubFoundAndSave(ExperimentPlanStatus.DRAFT);

    SnowflakeId returned = service.execute(validCommand().build());

    assertThat(returned).isEqualTo(experimentPlanId);
    ExperimentPlan saved = capturedSaved();
    assertThat(saved.getResult()).isEqualTo(RESULT);
    assertThat(saved.getLearning()).isEqualTo(LEARNING);
    assertThat(saved.getStatus()).isEqualTo(ExperimentPlanStatus.COMPLETED);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("実施中の実験計画に結果を記録したとき、状態が完了となる")
  void shouldRecordResultAndCompleteInProgress() {
    stubFoundAndSave(ExperimentPlanStatus.IN_PROGRESS);

    service.execute(validCommand().build());

    ExperimentPlan saved = capturedSaved();
    assertThat(saved.getResult()).isEqualTo(RESULT);
    assertThat(saved.getStatus()).isEqualTo(ExperimentPlanStatus.COMPLETED);
  }

  @Test
  @DisplayName("結果を記録したとき、ID・関連仮説・実験名・計画内容・作成日時は変わらない")
  void shouldKeepFieldsOutsideRecording() {
    stubFoundAndSave(ExperimentPlanStatus.DRAFT);

    service.execute(validCommand().build());

    ExperimentPlan saved = capturedSaved();
    assertThat(saved.getId()).isEqualTo(experimentPlanId);
    assertThat(saved.getHypothesisId()).isEqualTo(hypothesisId);
    assertThat(saved.getTitle()).isEqualTo(TITLE);
    assertThat(saved.getPlanContent()).isEqualTo(PLAN_CONTENT);
    assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
  }

  @Test
  @DisplayName("結果を記録したとき、ExperimentResultRecordedイベントが記録内容で1回発行される")
  void shouldPublishExperimentResultRecorded() {
    stubFoundAndSave(ExperimentPlanStatus.DRAFT);

    service.execute(validCommand().build());

    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue())
        .isInstanceOfSatisfying(
            ExperimentResultRecorded.class,
            event -> {
              assertThat(event.experimentPlanId()).isEqualTo(experimentPlanId);
              assertThat(event.hypothesisId()).isEqualTo(hypothesisId);
              assertThat(event.result()).isEqualTo(RESULT);
              assertThat(event.learning()).isEqualTo(LEARNING);
              assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
            });
  }

  @ParameterizedTest(name = "学び=[{0}]")
  @NullAndEmptySource
  @ValueSource(strings = {"   "})
  @DisplayName("学びが未入力・空白のみのとき、記録でき学びはnullとして保存・発行される")
  void shouldRecordWithoutLearning(String learning) {
    stubFoundAndSave(ExperimentPlanStatus.DRAFT);

    service.execute(validCommand().learning(learning).build());

    ExperimentPlan saved = capturedSaved();
    assertThat(saved.getResult()).isEqualTo(RESULT);
    assertThat(saved.getLearning()).isNull();
    assertThat(saved.getStatus()).isEqualTo(ExperimentPlanStatus.COMPLETED);
    ArgumentCaptor<ExperimentResultRecorded> captor =
        ArgumentCaptor.forClass(ExperimentResultRecorded.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue().learning()).isNull();
  }

  @Test
  @DisplayName("結果がnullのとき、IllegalArgumentExceptionとなり参照・保存・発行されない")
  void shouldRejectNullResult() {
    // Lombok の @NonNull により builder では null を渡せない場合があるため、引数なしコンストラクタで組み立てる
    RecordExperimentResultCommand command = new RecordExperimentResultCommand();
    command.setExperimentPlanId(experimentPlanId);
    command.setLearning(LEARNING);

    assertThatThrownBy(() -> service.execute(command)).isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(experimentPlanRepository, eventPublisher);
  }

  @ParameterizedTest(name = "結果=[{0}]")
  @ValueSource(strings = {"", "   "})
  @DisplayName("結果が空文字・空白のみのとき、IllegalArgumentExceptionとなり参照・保存・発行されない")
  void shouldRejectBlankResult(String result) {
    RecordExperimentResultCommand command = validCommand().result(result).build();

    assertThatThrownBy(() -> service.execute(command)).isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(experimentPlanRepository, eventPublisher);
  }

  @Test
  @DisplayName("実験計画IDがnullのとき、IllegalArgumentExceptionとなり参照・保存・発行されない")
  void shouldRejectNullExperimentPlanId() {
    RecordExperimentResultCommand command = new RecordExperimentResultCommand();
    command.setResult(RESULT);
    command.setLearning(LEARNING);

    assertThatThrownBy(() -> service.execute(command)).isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(experimentPlanRepository, eventPublisher);
  }

  @Test
  @DisplayName("存在しない実験計画に記録しようとしたとき、EntityNotFoundExceptionとなり保存・発行されない")
  void shouldThrowWhenExperimentPlanNotFound() {
    when(experimentPlanRepository.findById(experimentPlanId)).thenReturn(Optional.empty());
    RecordExperimentResultCommand command = validCommand().build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(EntityNotFoundException.class);
    verify(experimentPlanRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("完了した実験計画に再記録しようとしたとき、IllegalStateExceptionとなり値は変わらず保存・発行されない")
  void shouldRejectRecordingOnCompleted() {
    ExperimentPlan completed =
        ExperimentPlan.builder()
            .id(experimentPlanId)
            .hypothesisId(hypothesisId)
            .title(TITLE)
            .planContent(PLAN_CONTENT)
            .result("最初の結果")
            .learning("最初の学び")
            .status(ExperimentPlanStatus.COMPLETED)
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build();
    stubFound(completed);
    RecordExperimentResultCommand command = validCommand().build();

    assertThatThrownBy(() -> service.execute(command)).isInstanceOf(IllegalStateException.class);
    assertThat(completed.getResult()).isEqualTo("最初の結果");
    assertThat(completed.getLearning()).isEqualTo("最初の学び");
    assertThat(completed.getStatus()).isEqualTo(ExperimentPlanStatus.COMPLETED);
    assertThat(completed.getUpdatedAt()).isEqualTo(CREATED_AT);
    verify(experimentPlanRepository, never()).save(any());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("結果と学びは長さの上限なく記録できる（TEXT）")
  void shouldAcceptLongResultAndLearning() {
    stubFoundAndSave(ExperimentPlanStatus.DRAFT);

    service.execute(validCommand().result("あ".repeat(2001)).learning("い".repeat(2001)).build());

    ExperimentPlan saved = capturedSaved();
    assertThat(saved.getResult()).hasSize(2001);
    assertThat(saved.getLearning()).hasSize(2001);
  }
}
