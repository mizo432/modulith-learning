package undecided.agiloom.productDiscovery.internal;

import static org.assertj.core.api.Assertions.assertThat;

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
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.query.IssueQueryService;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.agiloom.productDiscovery.spi.IssueRegistered;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, IssueMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("課題登録の統合テスト")
class IssueMediumTest {

  static final List<IssueRegistered> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    IssueRegisteredRecorder issueRegisteredRecorder() {
      return new IssueRegisteredRecorder();
    }
  }

  static class IssueRegisteredRecorder {
    @EventListener
    void on(IssueRegistered event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private IssueQueryService issueQueryService;
  @Autowired private IssueRepository issueRepository;

  @BeforeEach
  void setUp() {
    issueRepository.deleteAll();
    RECORDED_EVENTS.clear();
  }

  private RegisterIssueCommand command() {
    return RegisterIssueCommand.builder()
        .title("見積もりの手戻りが多い")
        .background("要求の粒度がチームごとに異なる")
        .impact("スプリント計画が毎回やり直しになる")
        .reporter("山田 花子")
        .build();
  }

  @Test
  @DisplayName("課題を登録したとき、DBに保存され参照できる")
  void shouldPersistAndFindIssue() {
    SnowflakeId id = registerIssueCommandService.execute(command());

    Issue found = issueQueryService.findById(id).orElseThrow();
    assertThat(found.getTitle()).isEqualTo("見積もりの手戻りが多い");
    assertThat(found.getBackground()).isEqualTo("要求の粒度がチームごとに異なる");
    assertThat(found.getImpact()).isEqualTo("スプリント計画が毎回やり直しになる");
    assertThat(found.getReporter()).isEqualTo("山田 花子");
    assertThat(found.getStatus()).isEqualTo(IssueStatus.NEW);
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isNotNull();
  }

  @Test
  @DisplayName("課題名だけで登録したとき、任意項目はnullで保存される")
  void shouldPersistIssueWithTitleOnly() {
    SnowflakeId id =
        registerIssueCommandService.execute(RegisterIssueCommand.builder().title("課題名のみ").build());

    Issue found = issueQueryService.findById(id).orElseThrow();
    assertThat(found.getTitle()).isEqualTo("課題名のみ");
    assertThat(found.getBackground()).isNull();
    assertThat(found.getImpact()).isNull();
    assertThat(found.getReporter()).isNull();
  }

  @Test
  @DisplayName("課題を登録したとき、IssueRegisteredイベントが発行される")
  void shouldPublishIssueRegisteredEvent() {
    SnowflakeId id = registerIssueCommandService.execute(command());

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).issueId()).isEqualTo(id);
    assertThat(RECORDED_EVENTS.get(0).title()).isEqualTo("見積もりの手戻りが多い");
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("複数の課題を登録できる")
  void shouldRegisterMultipleIssues() {
    registerIssueCommandService.execute(command());
    registerIssueCommandService.execute(command());

    assertThat(issueRepository.count()).isEqualTo(2L);
  }
}
