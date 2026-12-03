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
import undecided.agiloom.requirementBacklog.spi.FeedbackStatus;
import undecided.agiloom.requirementBacklog.spi.FeedbackUpdated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("UpdateFeedbackCommandServiceの単体テスト（UC-BL-005）")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UpdateFeedbackCommandServiceTest {

  private static final SnowflakeId TEAM_ID = SnowflakeId.of(10L);
  private static final SnowflakeId MEMBER_ID = SnowflakeId.of(300L);
  private static final SnowflakeId OUTSIDER_ID = SnowflakeId.of(999L);
  private static final SnowflakeId FEEDBACK_ID = SnowflakeId.of(100L);

  @Mock private FeedbackRepository feedbackRepository;

  @Mock private ScrumTeamSubsetRepository scrumTeamSubsetRepository;

  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateFeedbackCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new UpdateFeedbackCommandService(
            feedbackRepository,
            scrumTeamSubsetRepository,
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
    Feedback feedback =
        Feedback.builder()
            .id(FEEDBACK_ID)
            .scrumTeamId(TEAM_ID)
            .content("画面の反応が遅い")
            .submitterEmployeeId(MEMBER_ID)
            .createdAt(LocalDateTime.now())
            .updatedAt(LocalDateTime.now())
            .build();
    when(feedbackRepository.findById(FEEDBACK_ID)).thenReturn(Optional.of(feedback));
    when(feedbackRepository.save(any(Feedback.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private UpdateFeedbackCommand command(FeedbackStatus status, String reason, SnowflakeId actor) {
    return UpdateFeedbackCommand.builder()
        .feedbackId(FEEDBACK_ID)
        .status(status)
        .handlingReason(reason)
        .actorEmployeeId(actor)
        .build();
  }

  @Nested
  @DisplayName("更新")
  class UpdateTest {

    @Test
    @DisplayName("状態と判断理由を更新したとき、更新内容が保存されEVT-BL-004が発行されること")
    void shouldUpdateAndPublishEvent() {
      service.execute(command(FeedbackStatus.CLASSIFIED, "次回スプリントで対応する", MEMBER_ID));

      ArgumentCaptor<Feedback> captor = ArgumentCaptor.forClass(Feedback.class);
      verify(feedbackRepository).save(captor.capture());
      Feedback saved = captor.getValue();
      assertThat(saved.getStatus()).isEqualTo(FeedbackStatus.CLASSIFIED);
      assertThat(saved.getHandlingReason()).isEqualTo("次回スプリントで対応する");

      ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
      verify(eventPublisher).publishEvent(eventCaptor.capture());
      assertThat(eventCaptor.getValue()).isInstanceOf(FeedbackUpdated.class);
      FeedbackUpdated event = (FeedbackUpdated) eventCaptor.getValue();
      assertThat(event.feedbackId()).isEqualTo(FEEDBACK_ID);
      assertThat(event.scrumTeamId()).isEqualTo(TEAM_ID);
      assertThat(event.status()).isEqualTo(FeedbackStatus.CLASSIFIED);
      assertThat(event.handlingReason()).isEqualTo("次回スプリントで対応する");
      assertThat(event.actorEmployeeId()).isEqualTo(MEMBER_ID);
      assertThat(event.occurredAt()).isNotNull();
    }

    @Test
    @DisplayName("カテゴリを指定して更新したとき、カテゴリが更新されること")
    void shouldUpdateCategory() {
      service.execute(
          UpdateFeedbackCommand.builder()
              .feedbackId(FEEDBACK_ID)
              .status(FeedbackStatus.CLASSIFIED)
              .category(FeedbackCategory.FEATURE_REQUEST)
              .actorEmployeeId(MEMBER_ID)
              .build());

      ArgumentCaptor<Feedback> captor = ArgumentCaptor.forClass(Feedback.class);
      verify(feedbackRepository).save(captor.capture());
      assertThat(captor.getValue().getCategory()).isEqualTo(FeedbackCategory.FEATURE_REQUEST);
    }

    @Test
    @DisplayName("カテゴリが設定済みのフィードバックをカテゴリ未指定で更新したとき、カテゴリがクリアされること")
    void shouldClearCategory() {
      Feedback categorized =
          Feedback.builder()
              .id(FEEDBACK_ID)
              .scrumTeamId(TEAM_ID)
              .content("画面の反応が遅い")
              .category(FeedbackCategory.QUESTION)
              .submitterEmployeeId(MEMBER_ID)
              .createdAt(LocalDateTime.now())
              .updatedAt(LocalDateTime.now())
              .build();
      when(feedbackRepository.findById(FEEDBACK_ID)).thenReturn(Optional.of(categorized));

      service.execute(command(FeedbackStatus.CLASSIFIED, "分類した", MEMBER_ID));

      ArgumentCaptor<Feedback> captor = ArgumentCaptor.forClass(Feedback.class);
      verify(feedbackRepository).save(captor.capture());
      assertThat(captor.getValue().getCategory()).isNull();
    }

    @Test
    @DisplayName("判断理由が1000文字を超えるとき、更新が拒否されること")
    void shouldRejectTooLongReason() {
      String tooLong = "あ".repeat(Feedback.HANDLING_REASON_MAX_LENGTH + 1);
      assertThatThrownBy(() -> service.execute(command(FeedbackStatus.HANDLED, tooLong, MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("handling reason");
      verify(feedbackRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("チームメンバーでない従業員が更新したとき、権限エラーになること")
    void shouldDenyOutsider() {
      assertThatThrownBy(
              () -> service.execute(command(FeedbackStatus.CLASSIFIED, "理由", OUTSIDER_ID)))
          .isInstanceOf(BacklogItemPermissionDeniedException.class);
      verify(feedbackRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    @DisplayName("存在しないフィードバックを更新したとき、エラーになること")
    void shouldRejectUnknownFeedback() {
      when(feedbackRepository.findById(FEEDBACK_ID)).thenReturn(Optional.empty());
      assertThatThrownBy(
              () -> service.execute(command(FeedbackStatus.CLASSIFIED, "理由", MEMBER_ID)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("not found");
      verify(feedbackRepository, never()).save(any());
      verify(eventPublisher, never()).publishEvent(any());
    }
  }
}
