package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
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
import undecided.agiloom.productDiscovery.internal.command.RecordExperimentResultCommand;
import undecided.agiloom.productDiscovery.internal.command.RecordExperimentResultCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.query.ExperimentPlanQueryService;
import undecided.agiloom.productDiscovery.spi.ExperimentPlan;
import undecided.agiloom.productDiscovery.spi.ExperimentPlanStatus;
import undecided.agiloom.productDiscovery.spi.ExperimentResultRecorded;
import undecided.supporting.snowflake.SnowflakeId;

/** 実験結果の記録（UC-DIS-026、#861）の統合テストです。 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({
  TestcontainersConfiguration.class,
  RecordExperimentResultMediumTest.RecordingConfiguration.class
})
@Transactional
@DisplayName("実験結果記録の統合テスト")
class RecordExperimentResultMediumTest {

  private static final String RESULT = "手戻り件数が12件から5件に減った";
  private static final String LEARNING = "見積もり前の分割は手戻り削減に効く";

  static final List<ExperimentResultRecorded> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    ExperimentResultRecordedRecorder experimentResultRecordedRecorder() {
      return new ExperimentResultRecordedRecorder();
    }
  }

  static class ExperimentResultRecordedRecorder {
    @EventListener
    void on(ExperimentResultRecorded event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private RecordExperimentResultCommandService recordExperimentResultCommandService;
  @Autowired private CreateExperimentPlanCommandService createExperimentPlanCommandService;
  @Autowired private CreateHypothesisCommandService createHypothesisCommandService;
  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private ExperimentPlanQueryService experimentPlanQueryService;
  @Autowired private ExperimentPlanRepository experimentPlanRepository;
  @Autowired private EntityManager entityManager;

  private SnowflakeId hypothesisId;
  private SnowflakeId experimentPlanId;

  @BeforeEach
  void setUp() {
    experimentPlanRepository.deleteAll();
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
    experimentPlanId =
        createExperimentPlanCommandService.execute(
            CreateExperimentPlanCommand.builder()
                .hypothesisId(hypothesisId)
                .title("要求分割の効果検証")
                .planContent("目的: 手戻り削減の確認。方法: 2スプリントで比較。期間: 4週間")
                .build());
    RECORDED_EVENTS.clear();
  }

  private RecordExperimentResultCommand command(String result, String learning) {
    return RecordExperimentResultCommand.builder()
        .experimentPlanId(experimentPlanId)
        .result(result)
        .learning(learning)
        .build();
  }

  private ExperimentPlan reloadFromDatabase() {
    entityManager.flush();
    entityManager.clear();
    return experimentPlanQueryService.findById(experimentPlanId).orElseThrow();
  }

  @Test
  @DisplayName("結果を記録したとき、DBに結果と学びと完了状態が保存され、作成時の項目は変わらない")
  void shouldPersistRecordedResult() {
    recordExperimentResultCommandService.execute(command(RESULT, LEARNING));

    ExperimentPlan found = reloadFromDatabase();
    assertThat(found.getResult()).isEqualTo(RESULT);
    assertThat(found.getLearning()).isEqualTo(LEARNING);
    assertThat(found.getStatus()).isEqualTo(ExperimentPlanStatus.COMPLETED);
    assertThat(found.getHypothesisId()).isEqualTo(hypothesisId);
    assertThat(found.getTitle()).isEqualTo("要求分割の効果検証");
    assertThat(found.getPlanContent()).isEqualTo("目的: 手戻り削減の確認。方法: 2スプリントで比較。期間: 4週間");
  }

  @Test
  @DisplayName("結果を記録したとき、ExperimentResultRecordedイベントが1回発行される")
  void shouldPublishExperimentResultRecorded() {
    recordExperimentResultCommandService.execute(command(RESULT, LEARNING));

    assertThat(RECORDED_EVENTS).hasSize(1);
    ExperimentResultRecorded event = RECORDED_EVENTS.get(0);
    assertThat(event.experimentPlanId()).isEqualTo(experimentPlanId);
    assertThat(event.hypothesisId()).isEqualTo(hypothesisId);
    assertThat(event.result()).isEqualTo(RESULT);
    assertThat(event.learning()).isEqualTo(LEARNING);
    assertThat(event.occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("完了した実験計画に再記録したとき、IllegalStateExceptionとなりDBの値は変わらずイベントも追加発行されない")
  void shouldRejectRecordingTwice() {
    recordExperimentResultCommandService.execute(command(RESULT, LEARNING));
    reloadFromDatabase();

    assertThatThrownBy(
            () -> recordExperimentResultCommandService.execute(command("上書きの結果", "上書きの学び")))
        .isInstanceOf(IllegalStateException.class);

    ExperimentPlan found = reloadFromDatabase();
    assertThat(found.getResult()).isEqualTo(RESULT);
    assertThat(found.getLearning()).isEqualTo(LEARNING);
    assertThat(RECORDED_EVENTS).hasSize(1);
  }

  @Test
  @DisplayName("存在しない実験計画に記録したとき、EntityNotFoundExceptionとなりイベントは発行されない")
  void shouldThrowWhenExperimentPlanNotFound() {
    RecordExperimentResultCommand command =
        RecordExperimentResultCommand.builder()
            .experimentPlanId(SnowflakeId.of(999_999L))
            .result(RESULT)
            .learning(LEARNING)
            .build();

    assertThatThrownBy(() -> recordExperimentResultCommandService.execute(command))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(RECORDED_EVENTS).isEmpty();
  }
}
