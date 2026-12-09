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
import undecided.agiloom.productDiscovery.internal.command.ConductKanoEvaluationCommand;
import undecided.agiloom.productDiscovery.internal.command.ConductKanoEvaluationCommandService;
import undecided.agiloom.productDiscovery.internal.command.CreateKanoQuestionnaireCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateKanoQuestionnaireCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterRequestCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterRequestCommandService;
import undecided.agiloom.productDiscovery.internal.query.KanoEvaluationQueryService;
import undecided.agiloom.productDiscovery.spi.KanoAnswer;
import undecided.agiloom.productDiscovery.spi.KanoClassification;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.agiloom.productDiscovery.spi.KanoEvaluationCompleted;
import undecided.agiloom.productDiscovery.spi.KanoResponse;
import undecided.supporting.snowflake.SnowflakeId;

/** Kano評価の実施（UC-DIS-023）の統合テストです（#858）。 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  KanoEvaluationConductMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("Kano評価実施の統合テスト")
class KanoEvaluationConductMediumTest {

  static final List<KanoEvaluationCompleted> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    KanoEvaluationCompletedRecorder kanoEvaluationCompletedRecorder() {
      return new KanoEvaluationCompletedRecorder();
    }
  }

  static class KanoEvaluationCompletedRecorder {
    @EventListener
    void on(KanoEvaluationCompleted event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private ConductKanoEvaluationCommandService conductKanoEvaluationCommandService;
  @Autowired private CreateKanoQuestionnaireCommandService createKanoQuestionnaireCommandService;
  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private RegisterRequestCommandService registerRequestCommandService;
  @Autowired private KanoEvaluationQueryService kanoEvaluationQueryService;
  @Autowired private KanoEvaluationRepository kanoEvaluationRepository;

  private SnowflakeId requestId;
  private SnowflakeId kanoEvaluationId;

  @BeforeEach
  void setUp() {
    kanoEvaluationRepository.deleteAll();
    RECORDED_EVENTS.clear();
    SnowflakeId issueId =
        registerIssueCommandService.execute(
            RegisterIssueCommand.builder().title("週次報告の作成に時間がかかる").build());
    requestId =
        registerRequestCommandService.execute(
            RegisterRequestCommand.builder()
                .issueId(issueId)
                .title("バックログをCSVで出力したい")
                .content("週次報告のためにプロダクトバックログを表計算ソフトで加工したい")
                .build());
    kanoEvaluationId =
        createKanoQuestionnaireCommandService.execute(
            CreateKanoQuestionnaireCommand.builder()
                .requestId(requestId)
                .functionalQuestion("バックログをCSVで出力できたら、どう感じますか？")
                .nonFunctionalQuestion("バックログをCSVで出力できなかったら、どう感じますか？")
                .build());
  }

  private ConductKanoEvaluationCommand command(SnowflakeId id) {
    return ConductKanoEvaluationCommand.builder()
        .kanoEvaluationId(id)
        .responses(
            List.of(
                new KanoResponse(KanoAnswer.LIKE, KanoAnswer.DISLIKE),
                new KanoResponse(KanoAnswer.LIKE, KanoAnswer.DISLIKE),
                new KanoResponse(KanoAnswer.NEUTRAL, KanoAnswer.NEUTRAL)))
        .build();
  }

  @Test
  @DisplayName("Kano評価を実施したとき、分類と回答数がDBに保存され参照できる")
  void shouldPersistClassificationAndResponseCount() {
    conductKanoEvaluationCommandService.execute(command(kanoEvaluationId));

    KanoEvaluation found = kanoEvaluationQueryService.findById(kanoEvaluationId).orElseThrow();
    assertThat(found.getClassification()).isEqualTo(KanoClassification.ONE_DIMENSIONAL);
    assertThat(found.getResponseCount()).isEqualTo(3);
    assertThat(found.getRequestId()).isEqualTo(requestId);
  }

  @Test
  @DisplayName("Kano評価を実施したとき、KanoEvaluationCompletedイベントが発行される")
  void shouldPublishKanoEvaluationCompletedEvent() {
    conductKanoEvaluationCommandService.execute(command(kanoEvaluationId));

    assertThat(RECORDED_EVENTS).hasSize(1);
    KanoEvaluationCompleted event = RECORDED_EVENTS.get(0);
    assertThat(event.kanoEvaluationId()).isEqualTo(kanoEvaluationId);
    assertThat(event.requestId()).isEqualTo(requestId);
    assertThat(event.responseCount()).isEqualTo(3);
    assertThat(event.classification()).isEqualTo(KanoClassification.ONE_DIMENSIONAL);
    assertThat(event.occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("存在しないKano評価を指定したとき、EntityNotFoundExceptionとなりイベントは発行されない")
  void shouldThrowWhenKanoEvaluationNotFound() {
    assertThatThrownBy(
            () -> conductKanoEvaluationCommandService.execute(command(SnowflakeId.of(999_999L))))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
