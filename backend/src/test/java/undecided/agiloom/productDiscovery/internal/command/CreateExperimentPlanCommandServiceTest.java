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
import undecided.agiloom.productDiscovery.internal.ExperimentPlanRepository;
import undecided.agiloom.productDiscovery.internal.HypothesisRepository;
import undecided.agiloom.productDiscovery.spi.ExperimentPlan;
import undecided.agiloom.productDiscovery.spi.ExperimentPlanCreated;
import undecided.agiloom.productDiscovery.spi.ExperimentPlanStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("CreateExperimentPlanCommandServiceのテスト")
class CreateExperimentPlanCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 10, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  private static final String TITLE = "要求分割の効果検証";
  private static final String PLAN_CONTENT = "目的: 手戻り削減の確認。方法: 2スプリントで比較。期間: 4週間";

  @Mock private ExperimentPlanRepository experimentPlanRepository;
  @Mock private HypothesisRepository hypothesisRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private CreateExperimentPlanCommandService service;
  private SnowflakeId experimentPlanId;
  private SnowflakeId hypothesisId;

  @BeforeEach
  void setUp() {
    experimentPlanId = SnowflakeId.of(860L);
    hypothesisId = SnowflakeId.of(845L);
    service =
        new CreateExperimentPlanCommandService(
            experimentPlanRepository,
            hypothesisRepository,
            snowflakeIdGenerator,
            eventPublisher,
            FIXED_CLOCK);
  }

  private CreateExperimentPlanCommand.CreateExperimentPlanCommandBuilder validCommand() {
    return CreateExperimentPlanCommand.builder()
        .hypothesisId(hypothesisId)
        .title(TITLE)
        .planContent(PLAN_CONTENT);
  }

  private void stubSave() {
    when(hypothesisRepository.existsById(hypothesisId)).thenReturn(true);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(experimentPlanId);
    when(experimentPlanRepository.save(any(ExperimentPlan.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private ExperimentPlan capturedSaved() {
    ArgumentCaptor<ExperimentPlan> captor = ArgumentCaptor.forClass(ExperimentPlan.class);
    verify(experimentPlanRepository).save(captor.capture());
    return captor.getValue();
  }

  @Test
  @DisplayName("実験計画を作成したとき、全項目が保存され状態が下書きとなりIDが返る")
  void shouldSaveExperimentPlanWithAllFields() {
    stubSave();

    SnowflakeId result = service.execute(validCommand().build());

    assertThat(result).isEqualTo(experimentPlanId);
    ExperimentPlan saved = capturedSaved();
    assertThat(saved.getId()).isEqualTo(experimentPlanId);
    assertThat(saved.getHypothesisId()).isEqualTo(hypothesisId);
    assertThat(saved.getTitle()).isEqualTo(TITLE);
    assertThat(saved.getPlanContent()).isEqualTo(PLAN_CONTENT);
    assertThat(saved.getStatus()).isEqualTo(ExperimentPlanStatus.DRAFT);
    assertThat(saved.getCreatedAt()).isEqualTo(FIXED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("実験計画を作成したとき、結果と学びは未記録（null）となる")
  void shouldCreateWithoutResultAndLearning() {
    stubSave();

    service.execute(validCommand().build());

    ExperimentPlan saved = capturedSaved();
    assertThat(saved.getResult()).isNull();
    assertThat(saved.getLearning()).isNull();
  }

  @Test
  @DisplayName("実験計画を作成したとき、ExperimentPlanCreatedイベントが発行される")
  void shouldPublishExperimentPlanCreatedEvent() {
    stubSave();

    service.execute(validCommand().build());

    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue())
        .isInstanceOfSatisfying(
            ExperimentPlanCreated.class,
            event -> {
              assertThat(event.experimentPlanId()).isEqualTo(experimentPlanId);
              assertThat(event.hypothesisId()).isEqualTo(hypothesisId);
              assertThat(event.title()).isEqualTo(TITLE);
              assertThat(event.planContent()).isEqualTo(PLAN_CONTENT);
              assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
            });
  }

  @Test
  @DisplayName("関連仮説が存在しないとき、EntityNotFoundExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenHypothesisNotFound() {
    when(hypothesisRepository.existsById(hypothesisId)).thenReturn(false);
    CreateExperimentPlanCommand command = validCommand().build();

    assertThatThrownBy(() -> service.execute(command)).isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(experimentPlanRepository, eventPublisher);
  }

  @Test
  @DisplayName("関連仮説IDがnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenHypothesisIdIsNull() {
    // Lombok の @NonNull により builder では null を渡せないため、引数なしコンストラクタで組み立てる
    CreateExperimentPlanCommand command = new CreateExperimentPlanCommand();
    command.setTitle(TITLE);
    command.setPlanContent(PLAN_CONTENT);

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(hypothesisRepository, experimentPlanRepository, eventPublisher);
  }

  @Test
  @DisplayName("実験名がnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTitleIsNull() {
    CreateExperimentPlanCommand command = new CreateExperimentPlanCommand();
    command.setHypothesisId(hypothesisId);
    command.setPlanContent(PLAN_CONTENT);

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(experimentPlanRepository, eventPublisher);
  }

  @Test
  @DisplayName("実験名が空のとき、IllegalArgumentExceptionとなり保存もイベント発行もされない")
  void shouldThrowWhenTitleIsEmpty() {
    CreateExperimentPlanCommand command = validCommand().title("").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(experimentPlanRepository, eventPublisher);
  }

  @Test
  @DisplayName("実験名が空白のみのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTitleIsBlank() {
    CreateExperimentPlanCommand command = validCommand().title("   ").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(experimentPlanRepository, eventPublisher);
  }

  @Test
  @DisplayName("計画内容がnullのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenPlanContentIsNull() {
    CreateExperimentPlanCommand command = new CreateExperimentPlanCommand();
    command.setHypothesisId(hypothesisId);
    command.setTitle(TITLE);

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(experimentPlanRepository, eventPublisher);
  }

  @Test
  @DisplayName("計画内容が空白のみのとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenPlanContentIsBlank() {
    CreateExperimentPlanCommand command = validCommand().planContent(" ").build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(experimentPlanRepository, eventPublisher);
  }

  @Test
  @DisplayName("実験名がちょうど200文字のとき、作成できる")
  void shouldAcceptTitleAtMaxLength() {
    stubSave();

    service.execute(validCommand().title("あ".repeat(ExperimentPlan.TITLE_MAX_LENGTH)).build());

    assertThat(capturedSaved().getTitle()).hasSize(200);
  }

  @Test
  @DisplayName("実験名が200文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTitleTooLong() {
    CreateExperimentPlanCommand command =
        validCommand().title("あ".repeat(ExperimentPlan.TITLE_MAX_LENGTH + 1)).build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(experimentPlanRepository, eventPublisher);
  }

  @Test
  @DisplayName("計画内容は長さの上限なく保存できる（TEXT）")
  void shouldAcceptLongPlanContent() {
    stubSave();

    service.execute(validCommand().planContent("あ".repeat(5000)).build());

    assertThat(capturedSaved().getPlanContent()).hasSize(5000);
  }
}
