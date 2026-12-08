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
import undecided.agiloom.productDiscovery.internal.command.CreateHypothesisCommand;
import undecided.agiloom.productDiscovery.internal.command.CreateHypothesisCommandService;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.query.HypothesisQueryService;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.agiloom.productDiscovery.spi.HypothesisCreated;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, HypothesisMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("仮説作成の統合テスト")
class HypothesisMediumTest {

  static final List<HypothesisCreated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    HypothesisCreatedRecorder hypothesisCreatedRecorder() {
      return new HypothesisCreatedRecorder();
    }
  }

  static class HypothesisCreatedRecorder {
    @EventListener
    void on(HypothesisCreated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private CreateHypothesisCommandService createHypothesisCommandService;
  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private HypothesisQueryService hypothesisQueryService;
  @Autowired private HypothesisRepository hypothesisRepository;

  private SnowflakeId issueId;

  @BeforeEach
  void setUp() {
    hypothesisRepository.deleteAll();
    RECORDED_EVENTS.clear();
    issueId =
        registerIssueCommandService.execute(
            RegisterIssueCommand.builder().title("見積もりの手戻りが多い").build());
  }

  private CreateHypothesisCommand command() {
    return CreateHypothesisCommand.builder()
        .issueId(issueId)
        .title("見積もり前に要求を分割すれば手戻りが減る")
        .hypothesisContent("要求をINVEST基準で分割してから見積もる")
        .verificationMethod("2スプリント分の手戻り件数を比較する")
        .build();
  }

  @Test
  @DisplayName("仮説を作成したとき、DBに保存され参照できる")
  void shouldPersistAndFindHypothesis() {
    SnowflakeId id = createHypothesisCommandService.execute(command());

    Hypothesis found = hypothesisQueryService.findById(id).orElseThrow();
    assertThat(found.getIssueId()).isEqualTo(issueId);
    assertThat(found.getTitle()).isEqualTo("見積もり前に要求を分割すれば手戻りが減る");
    assertThat(found.getHypothesisContent()).isEqualTo("要求をINVEST基準で分割してから見積もる");
    assertThat(found.getVerificationMethod()).isEqualTo("2スプリント分の手戻り件数を比較する");
    assertThat(found.getStatus()).isEqualTo(HypothesisStatus.UNVERIFIED);
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isNotNull();
  }

  @Test
  @DisplayName("仮説を作成したとき、HypothesisCreatedイベントが発行される")
  void shouldPublishHypothesisCreatedEvent() {
    SnowflakeId id = createHypothesisCommandService.execute(command());

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).hypothesisId()).isEqualTo(id);
    assertThat(RECORDED_EVENTS.get(0).issueId()).isEqualTo(issueId);
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("1つの課題に複数の仮説を作成できる")
  void shouldCreateMultipleHypothesesForOneIssue() {
    createHypothesisCommandService.execute(command());
    createHypothesisCommandService.execute(command());

    assertThat(hypothesisRepository.count()).isEqualTo(2L);
  }

  @Test
  @DisplayName("存在しない課題を指定したとき、EntityNotFoundExceptionとなり保存されない")
  void shouldThrowWhenIssueNotFound() {
    CreateHypothesisCommand command = command();
    command.setIssueId(SnowflakeId.of(999_999L));

    assertThatThrownBy(() -> createHypothesisCommandService.execute(command))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(hypothesisRepository.count()).isZero();
  }
}
