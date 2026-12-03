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
import undecided.agiloom.requirementBacklog.spi.Feedback;
import undecided.agiloom.requirementBacklog.spi.FeedbackCategory;
import undecided.agiloom.requirementBacklog.spi.FeedbackRegistered;
import undecided.agiloom.requirementBacklog.spi.FeedbackStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

@Tag("small")
@DisplayName("CreateFeedbackCommandServiceの単体テスト（UC-BL-004）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CreateFeedbackCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);
  private static final SnowflakeId PROBLEM_ID = SnowflakeId.of(555L);

  @Mock private FeedbackRepository feedbackRepository;

  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;

  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;

  @Mock private ApplicationEventPublisher eventPublisher;

  private CreateFeedbackCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new CreateFeedbackCommandService(
            feedbackRepository,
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
    when(feedbackRepository.save(any(Feedback.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private CreateFeedbackCommand command(String content, SnowflakeId actor) {
    return CreateFeedbackCommand.builder()
        .scrumTeamId(TEAM_ID)
        .content(content)
        .rating(5)
        .problemId(PROBLEM_ID)
        .actorEmployeeId(actor)
        .build();
  }

  @Nested
  @DisplayName("登録")
  class CreateTest {

    @Test
    @DisplayName("チームメンバーが内容・評価・関連課題を指定して登録したとき、フィードバックが新規状態で保存されEVT-BL-003が発行されること")
    void shouldCreateAndPublishEvent() {
      SnowflakeId result = service.execute(command("画面の反応が遅い", MEMBER_ID));

      assertThat(result).isEqualTo(SnowflakeId.of(100L));
      ArgumentCaptor<Feedback> captor = ArgumentCaptor.forClass(Feedback.class);
      verify(feedbackRepository).save(captor.capture());
      Feedback saved = captor.getValue();
      assertThat(saved.getContent()).isEqualTo("画面の反応が遅い");
      assertThat(saved.getRating()).isEqualTo(5);
      assertThat(saved.getProblemId()).isEqualTo(PROBLEM_ID);
      assertThat(saved.getStatus()).isEqualTo(FeedbackStatus.NEW);
      assertThat(saved.getScrumTeamId()).isEqualTo(TEAM_ID);
      assertThat(saved.getSubmitterEmployeeId()).isEqualTo(MEMBER_ID);

      ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
      verify(eventPublisher).publishEvent(eventCaptor.capture());
      assertThat(eventCaptor.getValue()).isInstanceOf(FeedbackRegistered.class);
      FeedbackRegistered event = (FeedbackRegistered) eventCaptor.getValue();
      assertThat(event.feedbackId()).isEqualTo(SnowflakeId.of(100L));
      assertThat(event.scrumTeamId()).isEqualTo(TEAM_ID);
      assertThat(event.content()).isEqualTo("画面の反応が遅い");
      assertThat(event.submitterEmployeeId()).isEqualTo(MEMBER_ID);
      assertThat(event.rating()).isEqualTo(5);
      assertThat(event.occurredAt()).isNotNull();
    }

    @Test
    @DisplayName("評価と関連課題を省略して登録したとき、未設定のまま保存されること")
    void shouldCreateWithoutRatingAndProblem() {
      service.execute(
          CreateFeedbackCommand.builder()
              .scrumTeamId(TEAM_ID)
              .content("ドキュメントが分かりにくい")
              .actorEmployeeId(MEMBER_ID)
              .build());

      ArgumentCaptor<Feedback> captor = ArgumentCaptor.forClass(Feedback.class);
      verify(feedbackRepository).save(captor.capture());
      Feedback saved = captor.getValue();
      assertThat(saved.getStatus()).isEqualTo(FeedbackStatus.NEW);
      assertThat(saved.getRating()).isNull();
      assertThat(saved.getProblemId()).isNull();
      assertThat(saved.getCategory()).isNull();
    }

    @Test
    @DisplayName("カテゴリを指定して登録したとき、カテゴリが保存されEVT-BL-003にカテゴリが含まれること")
    void shouldCreateWithCategory() {
      service.execute(
          CreateFeedbackCommand.builder()
              .scrumTeamId(TEAM_ID)
              .content("画面の反応が遅い")
              .category(FeedbackCategory.BUG_REPORT)
              .actorEmployeeId(MEMBER_ID)
              .build());

      ArgumentCaptor<Feedback> captor = ArgumentCaptor.forClass(Feedback.class);
      verify(feedbackRepository).save(captor.capture());
      assertThat(captor.getValue().getCategory()).isEqualTo(FeedbackCategory.BUG_REPORT);

      ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
      verify(eventPublisher).publishEvent(eventCaptor.capture());
      assertThat(eventCaptor.getValue()).isInstanceOf(FeedbackRegistered.class);
      FeedbackRegistered event = (FeedbackRegistered) eventCaptor.getValue();
      assertThat(event.category()).isEqualTo(FeedbackCategory.BUG_REPORT);
    }

    @Test
    @DisplayName("内容が空のとき、登録が拒否されること")
    void shouldRejectEmptyContent() {
      assertThatThrownBy(() -> service.execute(command("  ", MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("content");
      verify(feedbackRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("内容が2000文字を超えるとき、登録が拒否されること")
    void shouldRejectTooLongContent() {
      String tooLong = "あ".repeat(Feedback.CONTENT_MAX_LENGTH + 1);
      assertThatThrownBy(() -> service.execute(command(tooLong, MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("content");
      verify(feedbackRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("チームメンバーでない従業員が登録したとき、権限エラーになること")
    void shouldDenyOutsider() {
      assertThatThrownBy(() -> service.execute(command("画面の反応が遅い", OUTSIDER_ID)))
          .isInstanceOf(BacklogItemPermissionDeniedException.class);
      verify(feedbackRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }
  }
}
