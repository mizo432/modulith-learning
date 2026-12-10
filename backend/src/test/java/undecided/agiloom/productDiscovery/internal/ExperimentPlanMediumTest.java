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
import undecided.agiloom.productDiscovery.internal.command.CreateExperimentPlanCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateExperimentPlanCommandService;
import undecided.agiloom.productDiscovery.internal.command.CreateHypothesisCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateHypothesisCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.query.ExperimentPlanQueryService;
import undecided.agiloom.productDiscovery.spi.ExperimentPlan;
import undecided.agiloom.productDiscovery.spi.ExperimentPlanCreated;
import undecided.agiloom.productDiscovery.spi.ExperimentPlanStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, ExperimentPlanMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("実験計画作成の統合テスト")
class ExperimentPlanMediumTest {

  static final List<ExperimentPlanCreated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ExperimentPlanCreatedRecorder experimentPlanCreatedRecorder() {
      return new ExperimentPlanCreatedRecorder();
    }
  }

  static class ExperimentPlanCreatedRecorder {
    @EventListener
    void on(ExperimentPlanCreated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private CreateExperimentPlanCommandService createExperimentPlanCommandService;
  @Autowired private CreateHypothesisCommandService createHypothesisCommandService;
  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private ExperimentPlanQueryService experimentPlanQueryService;
  @Autowired private ExperimentPlanRepository experimentPlanRepository;

  private SnowflakeId hypothesisId;

  @BeforeEach
  void setUp() {
    experimentPlanRepository.deleteAll();
    RECORDED_EVENTS.clear();
    SnowflakeId issueId =
        registerIssueCommandService.execute(
            RegisterIssueCommand.builder().title("見積もりの手戻りが多い").build());
    hypothesisId =
        createHypothesisCommandService.execute(
            CreateHypothesisCommand.builder()
                .issueId(issueId)
                .title("見積もり前に要求を分割すれば手戻りが減る")
                .verificationMethod("2スプリント分の手戻り件数を比較する")
                .build());
  }

  private CreateExperimentPlanCommand command() {
    return CreateExperimentPlanCommand.builder()
        .hypothesisId(hypothesisId)
        .title("要求分割の効果検証")
        .planContent("目的: 手戻り削減の確認。方法: 2スプリントで比較。期間: 4週間")
        .build();
  }

  @Test
  @DisplayName("実験計画を作成したとき、DBに保存され参照できる")
  void shouldPersistAndFindExperimentPlan() {
    SnowflakeId id = createExperimentPlanCommandService.execute(command());

    ExperimentPlan found = experimentPlanQueryService.findById(id).orElseThrow();
    assertThat(found.getHypothesisId()).isEqualTo(hypothesisId);
    assertThat(found.getTitle()).isEqualTo("要求分割の効果検証");
    assertThat(found.getPlanContent()).isEqualTo("目的: 手戻り削減の確認。方法: 2スプリントで比較。期間: 4週間");
    assertThat(found.getResult()).isNull();
    assertThat(found.getLearning()).isNull();
    assertThat(found.getStatus()).isEqualTo(ExperimentPlanStatus.DRAFT);
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isNotNull();
  }

  @Test
  @DisplayName("実験計画を作成したとき、ExperimentPlanCreatedイベントが発行される")
  void shouldPublishExperimentPlanCreatedEvent() {
    SnowflakeId id = createExperimentPlanCommandService.execute(command());

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).experimentPlanId()).isEqualTo(id);
    assertThat(RECORDED_EVENTS.get(0).hypothesisId()).isEqualTo(hypothesisId);
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("1つの仮説に複数の実験計画を作成できる")
  void shouldCreateMultipleExperimentPlansForOneHypothesis() {
    createExperimentPlanCommandService.execute(command());
    createExperimentPlanCommandService.execute(command());

    assertThat(experimentPlanRepository.count()).isEqualTo(2L);
  }

  @Test
  @DisplayName("存在しない仮説を指定したとき、EntityNotFoundExceptionとなり保存されない")
  void shouldThrowWhenHypothesisNotFound() {
    CreateExperimentPlanCommand command = command();
    command.setHypothesisId(SnowflakeId.of(999_999L));

    assertThatThrownBy(() -> createExperimentPlanCommandService.execute(command))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(experimentPlanRepository.count()).isZero();
  }
}
