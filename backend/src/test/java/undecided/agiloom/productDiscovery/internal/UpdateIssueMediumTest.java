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
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.command.UpdateIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.UpdateIssueCommandService;
import undecided.agiloom.productDiscovery.internal.query.IssueQueryService;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.agiloom.productDiscovery.spi.IssueUpdated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, UpdateIssueMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("課題更新の統合テスト")
class UpdateIssueMediumTest {

  static final List<IssueUpdated> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    IssueUpdatedRecorder issueUpdatedRecorder() {
      return new IssueUpdatedRecorder();
    }
  }

  static class IssueUpdatedRecorder {
    @EventListener
    void on(IssueUpdated event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private UpdateIssueCommandService updateIssueCommandService;
  @Autowired private IssueQueryService issueQueryService;
  @Autowired private IssueRepository issueRepository;

  private SnowflakeId issueId;

  @BeforeEach
  void setUp() {
    issueRepository.deleteAll();
    RECORDED_EVENTS.clear();
    issueId =
        registerIssueCommandService.execute(
            RegisterIssueCommand.builder().title("見積もりの手戻りが多い").reporter("山田 花子").build());
  }

  private UpdateIssueCommand command(IssueStatus status) {
    return UpdateIssueCommand.builder()
        .issueId(issueId)
        .title("見積もりの手戻りが多い（再定義）")
        .background("要求の粒度がチームごとに異なる")
        .impact("スプリント計画が毎回やり直しになる")
        .status(status)
        .build();
  }

  @Test
  @DisplayName("課題を更新したとき、更新内容がDBに保存され報告者は変わらない")
  void shouldPersistUpdatedIssue() {
    updateIssueCommandService.execute(command(IssueStatus.INVESTIGATING));
    issueRepository.flush();

    Issue found = issueQueryService.findById(issueId).orElseThrow();
    assertThat(found.getTitle()).isEqualTo("見積もりの手戻りが多い（再定義）");
    assertThat(found.getBackground()).isEqualTo("要求の粒度がチームごとに異なる");
    assertThat(found.getImpact()).isEqualTo("スプリント計画が毎回やり直しになる");
    assertThat(found.getReporter()).isEqualTo("山田 花子");
    assertThat(found.getStatus()).isEqualTo(IssueStatus.INVESTIGATING);
  }

  @Test
  @DisplayName("課題を更新したとき、IssueUpdatedイベントが発行される")
  void shouldPublishIssueUpdatedEvent() {
    updateIssueCommandService.execute(command(IssueStatus.INVESTIGATING));

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).issueId()).isEqualTo(issueId);
    assertThat(RECORDED_EVENTS.get(0).status()).isEqualTo(IssueStatus.INVESTIGATING);
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("調査中を経て解決した課題は、それ以上更新できない")
  void shouldRejectUpdateAfterResolved() {
    updateIssueCommandService.execute(command(IssueStatus.INVESTIGATING));
    updateIssueCommandService.execute(command(IssueStatus.RESOLVED));
    issueRepository.flush();

    assertThat(issueQueryService.findById(issueId).orElseThrow().getStatus())
        .isEqualTo(IssueStatus.RESOLVED);
    assertThatThrownBy(() -> updateIssueCommandService.execute(command(IssueStatus.RESOLVED)))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("存在しない課題を更新したとき、EntityNotFoundExceptionとなる")
  void shouldThrowWhenIssueMissing() {
    UpdateIssueCommand command =
        UpdateIssueCommand.builder()
            .issueId(SnowflakeId.of(999_999L))
            .title("課題")
            .status(IssueStatus.NEW)
            .build();

    assertThatThrownBy(() -> updateIssueCommandService.execute(command))
        .isInstanceOf(EntityNotFoundException.class);
  }
}
