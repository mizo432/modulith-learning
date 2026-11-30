package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.requirementBacklog.spi.IssueRegistered;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssue;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssueStatus;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssueUrgency;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("CreateRegisteredIssueCommandServiceの単体テスト（UC-BL-001）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CreateRegisteredIssueCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);

  @Mock private RegisteredIssueRepository registeredIssueRepository;

  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;

  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;

  @Mock private ApplicationEventPublisher eventPublisher;

  private CreateRegisteredIssueCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new CreateRegisteredIssueCommandService(
            registeredIssueRepository,
            scrumTeamSubsetRepository,
            snowflakeIdGenerator,
            eventPublisher,
            Clock.systemDefaultZone());
    ScrumTeamSubset team =
        ScrumTeamSubset.builder()
            .id(TEAM_ID)
            .name("Test Team")
            .memberEmployeeIds(List.of(MEMBER_ID))
            .updatedAt(LocalDateTime.now())
            .build();
    when(scrumTeamSubsetRepository.findById(TEAM_ID)).thenReturn(Optional.of(team));
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(SnowflakeId.of(100L));
    when(registeredIssueRepository.save(any(RegisteredIssue.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private CreateRegisteredIssueCommand command(String title, String details, SnowflakeId actor) {
    return CreateRegisteredIssueCommand.builder()
        .scrumTeamId(TEAM_ID)
        .title(title)
        .details(details)
        .impact("リリースが遅れる")
        .background("現行の手作業に時間がかかっている")
        .actorEmployeeId(actor)
        .build();
  }

  @Nested
  @DisplayName("登録")
  class CreateTest {

    @Test
    @DisplayName("チームメンバーが課題名と詳細を指定して登録したとき、課題が保存されEVT-BL-001が発行されること")
    void shouldCreateAndPublishEvent() {
      SnowflakeId result = service.execute(command("集計作業の自動化", "手作業の集計を自動化したい", MEMBER_ID));

      assertThat(result).isEqualTo(SnowflakeId.of(100L));
      ArgumentCaptor<RegisteredIssue> captor = ArgumentCaptor.forClass(RegisteredIssue.class);
      verify(registeredIssueRepository).save(captor.capture());
      RegisteredIssue saved = captor.getValue();
      assertThat(saved.getTitle()).isEqualTo("集計作業の自動化");
      assertThat(saved.getDetails()).isEqualTo("手作業の集計を自動化したい");
      assertThat(saved.getImpact()).isEqualTo("リリースが遅れる");
      assertThat(saved.getBackground()).isEqualTo("現行の手作業に時間がかかっている");
      assertThat(saved.getScrumTeamId()).isEqualTo(TEAM_ID);
      assertThat(saved.getRegistrantEmployeeId()).isEqualTo(MEMBER_ID);

      ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
      verify(eventPublisher).publishEvent(eventCaptor.capture());
      assertThat(eventCaptor.getValue()).isInstanceOf(IssueRegistered.class);
      IssueRegistered event = (IssueRegistered) eventCaptor.getValue();
      assertThat(event.issueId()).isEqualTo(SnowflakeId.of(100L));
      assertThat(event.scrumTeamId()).isEqualTo(TEAM_ID);
      assertThat(event.title()).isEqualTo("集計作業の自動化");
      assertThat(event.registrantEmployeeId()).isEqualTo(MEMBER_ID);
      assertThat(event.occurredAt()).isNotNull();
    }

    @Test
    @DisplayName("緊急度を指定して登録したとき、状態は未対応で緊急度が保持されること")
    void shouldCreateWithUrgencyAndOpenStatus() {
      service.execute(
          CreateRegisteredIssueCommand.builder()
              .scrumTeamId(TEAM_ID)
              .title("検索が遅い")
              .details("一覧表示に10秒かかる")
              .urgency(RegisteredIssueUrgency.HIGH)
              .actorEmployeeId(MEMBER_ID)
              .build());

      ArgumentCaptor<RegisteredIssue> captor = ArgumentCaptor.forClass(RegisteredIssue.class);
      verify(registeredIssueRepository).save(captor.capture());
      RegisteredIssue saved = captor.getValue();
      assertThat(saved.getStatus()).isEqualTo(RegisteredIssueStatus.OPEN);
      assertThat(saved.getUrgency()).isEqualTo(RegisteredIssueUrgency.HIGH);
    }

    @Test
    @DisplayName("緊急度を指定せずに登録したとき、状態は未対応で緊急度は未設定となること")
    void shouldCreateWithoutUrgency() {
      service.execute(command("課題名", "詳細", MEMBER_ID));

      ArgumentCaptor<RegisteredIssue> captor = ArgumentCaptor.forClass(RegisteredIssue.class);
      verify(registeredIssueRepository).save(captor.capture());
      RegisteredIssue saved = captor.getValue();
      assertThat(saved.getStatus()).isEqualTo(RegisteredIssueStatus.OPEN);
      assertThat(saved.getUrgency()).isNull();
    }

    @Test
    @DisplayName("課題名が空のとき、登録が拒否されること")
    void shouldRejectEmptyTitle() {
      assertThatThrownBy(() -> service.execute(command("  ", "詳細", MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("title");
      verify(registeredIssueRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("詳細が空のとき、登録が拒否されること")
    void shouldRejectEmptyDetails() {
      assertThatThrownBy(() -> service.execute(command("課題名", " ", MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("details");
      verify(registeredIssueRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("詳細が2000文字を超えるとき、登録が拒否されること")
      void shouldRejectTooLongDetails() {
      String tooLong = "あ".repeat(RegisteredIssue.DETAILS_MAX_LENGTH + 1);
      assertThatThrownBy(() -> service.execute(command("課題名", tooLong, MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("details");
      verify(registeredIssueRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("チームメンバーでない従業員が登録したとき、権限エラーになること")
    void shouldDenyOutsider() {
      assertThatThrownBy(() -> service.execute(command("課題名", "詳細", OUTSIDER_ID)))
          .isInstanceOf(BacklogItemPermissionDeniedException.class);
      verify(registeredIssueRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }
  }
}
