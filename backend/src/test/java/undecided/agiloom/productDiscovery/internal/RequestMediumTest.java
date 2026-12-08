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
import undecided.agiloom.productDiscovery.internal.command.RegisterRequestCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterRequestCommandService;
import undecided.agiloom.productDiscovery.internal.query.RequestQueryService;
import undecided.agiloom.productDiscovery.spi.Request;
import undecided.agiloom.productDiscovery.spi.RequestRegistered;
import undecided.agiloom.productDiscovery.spi.RequestStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, RequestMediumTest.RecordingConfiguration.class})
@Transactional
@DisplayName("要望登録の統合テスト")
class RequestMediumTest {

  static final List<RequestRegistered> RECORDED_EVENTS = new CopyOnWriteArrayList<>();

  @TestConfiguration
  static class RecordingConfiguration {
    @Bean
    RequestRegisteredRecorder requestRegisteredRecorder() {
      return new RequestRegisteredRecorder();
    }
  }

  static class RequestRegisteredRecorder {
    @EventListener
    void on(RequestRegistered event) {
      RECORDED_EVENTS.add(event);
    }
  }

  @Autowired private RegisterRequestCommandService registerRequestCommandService;
  @Autowired private RegisterIssueCommandService registerIssueCommandService;
  @Autowired private RequestQueryService requestQueryService;
  @Autowired private RequestRepository requestRepository;

  private SnowflakeId issueId;

  @BeforeEach
  void setUp() {
    requestRepository.deleteAll();
    RECORDED_EVENTS.clear();
    issueId =
        registerIssueCommandService.execute(
            RegisterIssueCommand.builder().title("週次報告の作成に時間がかかる").build());
  }

  private RegisterRequestCommand command() {
    return RegisterRequestCommand.builder()
        .issueId(issueId)
        .title("バックログをCSVで出力したい")
        .content("週次報告のためにプロダクトバックログを表計算ソフトで加工したい")
        .submitter("山田太郎")
        .build();
  }

  @Test
  @DisplayName("要望を登録したとき、DBに保存され参照できる")
  void shouldPersistAndFindRequest() {
    SnowflakeId id = registerRequestCommandService.execute(command());

    Request found = requestQueryService.findById(id).orElseThrow();
    assertThat(found.getIssueId()).isEqualTo(issueId);
    assertThat(found.getTitle()).isEqualTo("バックログをCSVで出力したい");
    assertThat(found.getContent()).isEqualTo("週次報告のためにプロダクトバックログを表計算ソフトで加工したい");
    assertThat(found.getSubmitter()).isEqualTo("山田太郎");
    assertThat(found.getStatus()).isEqualTo(RequestStatus.NEW);
    assertThat(found.getCreatedAt()).isNotNull();
    assertThat(found.getUpdatedAt()).isNotNull();
  }

  @Test
  @DisplayName("要望を登録したとき、RequestRegisteredイベントが発行される")
  void shouldPublishRequestRegisteredEvent() {
    SnowflakeId id = registerRequestCommandService.execute(command());

    assertThat(RECORDED_EVENTS).hasSize(1);
    assertThat(RECORDED_EVENTS.get(0).requestId()).isEqualTo(id);
    assertThat(RECORDED_EVENTS.get(0).issueId()).isEqualTo(issueId);
    assertThat(RECORDED_EVENTS.get(0).occurredAt()).isNotNull();
  }

  @Test
  @DisplayName("1つの課題に複数の要望を登録できる")
  void shouldRegisterMultipleRequestsForOneIssue() {
    registerRequestCommandService.execute(command());
    registerRequestCommandService.execute(command());

    assertThat(requestRepository.count()).isEqualTo(2L);
  }

  @Test
  @DisplayName("存在しない課題を指定したとき、EntityNotFoundExceptionとなり保存されない")
  void shouldThrowWhenIssueNotFound() {
    RegisterRequestCommand command = command();
    command.setIssueId(SnowflakeId.of(999_999L));

    assertThatThrownBy(() -> registerRequestCommandService.execute(command))
        .isInstanceOf(EntityNotFoundException.class);
    assertThat(requestRepository.count()).isZero();
  }
}
