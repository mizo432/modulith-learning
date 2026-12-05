package undecided.agiloom.requirementBacklog.internal;
import java.time.LocalDateTime;
import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemComment;
import undecided.agiloom.requirementBacklog.spi.BacklogItemCommentAdded;
import undecided.agiloom.requirementBacklog.spi.MentionNotificationSent;
import undecided.association.relationshipMgmt.personRole.spi.employees.EmployeeEmailQuery;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * テストリスト項目1: コメントを追加したとき、BacklogItemCommentAddedイベントが発行される
 *
 * <p>AddBacklogItemCommentCommandService がコメント追加時にイベントを発行することを検証する。
 */
@Tag("small")
@DisplayName("AddBacklogItemCommentCommandServiceのイベント発行テスト")
@ExtendWith(MockitoExtension.class)
class AddBacklogItemCommentCommandServiceEventTest {

  private static final long ITEM_ID_VALUE = 10L;
  private static final long AUTHOR_ID_VALUE = 100L;
  private static final long COMMENT_ID_VALUE = 1000L;

  private static final SnowflakeId ITEM_ID = SnowflakeId.of(ITEM_ID_VALUE);
  private static final SnowflakeId AUTHOR_ID = SnowflakeId.of(AUTHOR_ID_VALUE);
  private static final SnowflakeId COMMENT_ID = SnowflakeId.of(COMMENT_ID_VALUE);
  private static final SnowflakeId MENTION_1_ID = SnowflakeId.of(200L);
  private static final SnowflakeId MENTION_2_ID = SnowflakeId.of(300L);

  @Mock
  private BacklogItemCommentRepository backlogItemCommentRepository;

  @Mock
  private BacklogItemRepository backlogItemRepository;

  @Mock
  private CommentParticipantSubsetRepository commentParticipantSubsetRepository;

  @Mock
  private SnowflakeIdGenerator snowflakeIdGenerator;

  @Mock
  private ApplicationEventPublisher eventPublisher;

  @Mock
  private EmployeeEmailQuery employeeEmailQuery;

  private AddBacklogItemCommentCommandService service;

  @BeforeEach
  void setUp() {
    service =
        new AddBacklogItemCommentCommandService(
            backlogItemRepository,
            backlogItemCommentRepository,
            commentParticipantSubsetRepository,
            snowflakeIdGenerator,
            eventPublisher,
            employeeEmailQuery, Clock.systemDefaultZone());
  }

  @Nested
  @DisplayName("execute メソッドのイベント発行テスト")
  class ExecuteEventTest {

    @Test
    @DisplayName("コメントを追加したとき、BacklogItemCommentAddedイベントが発行される")
    void shouldPublishCommentAddedEvent() {
      // Arrange: テストリスト項目1
      BacklogItem item =
          BacklogItem.builder().id(ITEM_ID).title("Test Item").creatorName("Creator").createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now()).build();
      when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item));
      when(snowflakeIdGenerator.nextIdValue()).thenReturn(COMMENT_ID);

      BacklogItemComment savedComment =
          BacklogItemComment.builder()
              .id(COMMENT_ID)
              .backlogItem(item)
              .authorEmployeeId(AUTHOR_ID)
              .authorName("Author")
              .body("Test comment")
              .createdAt(LocalDateTime.now()).build();
      when(backlogItemCommentRepository.save(any(BacklogItemComment.class))).thenReturn(savedComment);

      AddBacklogItemCommentCommand command =
          AddBacklogItemCommentCommand.builder()
              .backlogItemId(ITEM_ID)
              .authorEmployeeId(AUTHOR_ID)
              .authorName("Author")
              .authorEmail("author@example.com")
              .body("Test comment")
              .build();

      // Act
      SnowflakeId resultId = service.execute(command);

      // Assert: コメントが保存され、イベントが発行される
      assertThat(resultId).isEqualTo(COMMENT_ID);
      verify(eventPublisher).publishEvent(any(BacklogItemCommentAdded.class));
    }
  }

  @Nested
  @DisplayName("メンション通知イベントの発行テスト")
  class MentionEventTest {

    private AddBacklogItemCommentCommand commandWithMentions(List<SnowflakeId> mentionedIds) {
      BacklogItem item =
          BacklogItem.builder().id(ITEM_ID).title("Test Item").creatorName("Creator").createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now()).build();
      when(backlogItemRepository.findById(ITEM_ID)).thenReturn(Optional.of(item));
      when(snowflakeIdGenerator.nextIdValue()).thenReturn(COMMENT_ID);
      BacklogItemComment savedComment =
          BacklogItemComment.builder()
              .id(COMMENT_ID)
              .backlogItem(item)
              .authorEmployeeId(AUTHOR_ID)
              .authorName("Author")
              .body("Test comment")
              .createdAt(LocalDateTime.now()).build();
      when(backlogItemCommentRepository.save(any(BacklogItemComment.class))).thenReturn(savedComment);
      return AddBacklogItemCommentCommand.builder()
          .backlogItemId(ITEM_ID)
          .authorEmployeeId(AUTHOR_ID)
          .authorName("Author")
          .authorEmail("author@example.com")
          .body("Test comment")
          .mentionedEmployeeIds(mentionedIds)
          .build();
    }

    @Test
    @DisplayName("メンション先を指定してコメントを追加したとき、MentionNotificationSentが重複除去済みのID一覧で発行される")
    void shouldPublishMentionEventWithDistinctIds() {
      AddBacklogItemCommentCommand command =
          commandWithMentions(List.of(MENTION_1_ID, MENTION_2_ID, MENTION_1_ID));

      service.execute(command);

      ArgumentCaptor<MentionNotificationSent> captor =
          ArgumentCaptor.forClass(MentionNotificationSent.class);
      verify(eventPublisher).publishEvent(captor.capture());
      assertThat(captor.getValue().backlogItemId()).isEqualTo(ITEM_ID);
      assertThat(captor.getValue().commentId()).isEqualTo(COMMENT_ID);
      assertThat(captor.getValue().authorEmployeeId()).isEqualTo(AUTHOR_ID);
      assertThat(captor.getValue().mentionedEmployeeIds())
          .containsExactly(MENTION_1_ID, MENTION_2_ID);
    }

    @Test
    @DisplayName("メンション先を指定せずにコメントを追加したとき、MentionNotificationSentは発行されない")
    void shouldNotPublishMentionEventWhenNotSpecified() {
      AddBacklogItemCommentCommand command = commandWithMentions(null);

      service.execute(command);

      verify(eventPublisher, never()).publishEvent(any(MentionNotificationSent.class));
    }

    @Test
    @DisplayName("メンション先が空リストのとき、MentionNotificationSentは発行されない")
    void shouldNotPublishMentionEventWhenEmpty() {
      AddBacklogItemCommentCommand command = commandWithMentions(List.of());

      service.execute(command);

      verify(eventPublisher, never()).publishEvent(any(MentionNotificationSent.class));
    }
  }
}

