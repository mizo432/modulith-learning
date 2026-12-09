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
import undecided.agiloom.productDiscovery.internal.command.CreateKanoQuestionnaireCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateKanoQuestionnaireCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterRequestCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterRequestCommandService;
import undecided.agiloom.productDiscovery.internal.query.KanoEvaluationQueryService;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.agiloom.productDiscovery.spi.KanoQuestionnaireCreated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, KanoEvaluationMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("Kano質問票作成の統合テスト")
class KanoEvaluationMediumTest {

  static final List<KanoQuestionnaireCreated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    KanoQuestionnaireCreatedRecorder kanoQuestionnaireCreatedRecorder() {
      return new KanoQuestionnaireCreatedRecorder();
    }
  }

  static class KanoQuestionnaireCreatedRecorder {
    @EventListener
    void on(KanoQuestionnaireCreated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private CreateKanoQuestionnaireCommandService createKanoQuestionnaireCommandService;
  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private RegisterRequestCommandService registerRequestCommandService;
  @Autowired private KanoEvaluationQueryService kanoEvaluationQueryService;
  @Autowired private KanoEvaluationRepository kanoEvaluationRepository;

  private SnowflakeId requestId;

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
  }

  private CreateKanoQuestionnaireCommand command() {
    return CreateKanoQuestionnaireCommand.builder()
        .requestId(requestId)
        .questionId("Q-001")
        .functionalQuestion("バックログをCSVで出力できたら、どう感じますか？")
        .nonFunctionalQuestion("バックログをCSVで出力できなかったら、どう感じますか？")
        .build();
  }

  @Test
  @DisplayName("Kano質問票を作成したとき、DBに保存され参照できる")
  void shouldPersistAndFindKanoEvaluation() {
    SnowflakeId id = createKanoQuestionnaireCommandService.execute(command());

    KanoEvaluation found = kanoEvaluationQueryService.findById(id).orElseThrow();
    assertThat(found.getRequestId()).isEqualTo(requestId);
    assertThat(found.getQuestionId()).isEqualTo("Q-001");
    assertThat(found.getFunctionalQuestion()).isEqualTo("バックログをCSVで出力できたら、どう感じますか？");
    assertThat(found.getNonFunctionalQuestion()).isEqualTo("バックログをCSVで出力できなかったら、どう感じますか？");
    assertThat(found.getResponseCount()).isNull();
    assertThat(found.getClassification()).isNull();
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isNotNull();
  }

  @Test
  @DisplayName("Kano質問票を作成したとき、KanoQuestionnaireCreatedイベントが発行される")
  void shouldPublishKanoQuestionnaireCreatedEvent() {
    SnowflakeId id = createKanoQuestionnaireCommandService.execute(command());

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).kanoEvaluationId()).isEqualTo(id);
    assertThat(RECORDED_EVENTS.get(0).requestId()).isEqualTo(requestId);
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("1つの要望に複数のKano質問票を作成できる")
  void shouldCreateMultipleQuestionnairesForOneRequest() {
    createKanoQuestionnaireCommandService.execute(command());
    createKanoQuestionnaireCommandService.execute(command());

    assertThat(kanoEvaluationRepository.count()).isEqualTo(2L);
  }

  @Test
  @DisplayName("存在しない要望を指定したとき、EntityNotFoundExceptionとなり保存されない")
  void shouldThrowWhenRequestNotFound() {
    CreateKanoQuestionnaireCommand command = command();
    command.setRequestId(SnowflakeId.of(999_999L));

    assertThatThrownBy(() -> createKanoQuestionnaireCommandService.execute(command))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(kanoEvaluationRepository.count()).isZero();
  }
}
