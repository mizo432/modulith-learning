package undecided.agiloom.requirementBacklog.internal;
import java.time.Clock;

import static com.github.mizo432.shared.common.precondition.StringPrecondition.checkNonEmpty;

import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemComment;
import undecided.agiloom.requirementBacklog.spi.BacklogItemCommentAdded;
import undecided.agiloom.requirementBacklog.spi.MentionNotificationSent;
import undecided.association.relationshipMgmt.personRole.spi.employees.EmployeeEmailQuery;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** バックログアイテムへコメントを追加するコマンドサービス。 */
@Service
@Transactional
class AddBacklogItemCommentCommandService {

  private final BacklogItemRepository backlogItemRepository;
  private final BacklogItemCommentRepository backlogItemCommentRepository;
  private final CommentParticipantSubsetRepository commentParticipantSubsetRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final EmployeeEmailQuery employeeEmailQuery;
  private final Clock clock;

  AddBacklogItemCommentCommandService(
      BacklogItemRepository backlogItemRepository,
      BacklogItemCommentRepository backlogItemCommentRepository,
      CommentParticipantSubsetRepository commentParticipantSubsetRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      EmployeeEmailQuery employeeEmailQuery,
      Clock clock) {
    this.backlogItemRepository = backlogItemRepository;
    this.backlogItemCommentRepository = backlogItemCommentRepository;
    this.commentParticipantSubsetRepository = commentParticipantSubsetRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.employeeEmailQuery = employeeEmailQuery;
    this.clock = clock;
  }

  SnowflakeId execute(@NonNull AddBacklogItemCommentCommand command) {
    checkNonEmpty(command.getAuthorName(), () -> new IllegalArgumentException("Author name must not be empty"));
    checkNonEmpty(command.getBody(), () -> new IllegalArgumentException("Comment body must not be empty"));

    // 親コメントの検証（backlogItem検証より前に実行）
    BacklogItemComment parentComment = null;
    if (command.getParentCommentId() != null) {
      parentComment =
          backlogItemCommentRepository
              .findById(command.getParentCommentId())
              .orElseThrow(
                  () -> new IllegalArgumentException(
                      "Parent comment not found: " + command.getParentCommentId()));

      // 親コメントが同じbacklogItemに属するか検証
      if (!parentComment.getBacklogItem().getId().equals(command.getBacklogItemId())) {
        throw new IllegalArgumentException(
            "Parent comment belongs to a different backlog item");
      }

      // 返信への返信は許可しない（ネストは1階層まで）
      if (parentComment.getParentComment() != null) {
        throw new IllegalArgumentException("返信コメントに返信することはできません");
      }
    }

    BacklogItem backlogItem =
        backlogItemRepository
            .findById(command.getBacklogItemId())
            .orElseThrow(
                () -> new IllegalArgumentException("BacklogItem not found: " + command.getBacklogItemId()));

    SnowflakeId newId = snowflakeIdGenerator.nextIdValue();

    // 自身を親とするチェック（採番されたIDが親コメントIDと一致する場合）
    if (parentComment != null && newId.equals(parentComment.getId())) {
      throw new IllegalArgumentException("コメントを自身の子返信として追加することはできません");
    }

    // 投稿者IDからメールアドレスを解決（解決できない場合は空文字）
    String authorEmail = "";
    if (command.getAuthorEmployeeId() != null) {
      authorEmail = employeeEmailQuery.resolveEmailByEmployeeId(command.getAuthorEmployeeId()).orElse("");
    }

    BacklogItemComment comment =
        BacklogItemComment.builder()
            .id(newId)
            .backlogItem(backlogItem)
            .authorEmployeeId(command.getAuthorEmployeeId())
            .authorName(command.getAuthorName())
            .body(command.getBody())
            .parentComment(parentComment)
            .createdAt(LocalDateTime.now(clock))
            .build();

    BacklogItemComment saved = backlogItemCommentRepository.save(comment);

    recordParticipantIfAbsent(command, authorEmail);

    // コメント追加イベントを発行
    eventPublisher.publishEvent(
        new BacklogItemCommentAdded(
            command.getBacklogItemId(),
            saved.getId(),
            command.getAuthorEmployeeId(),
            command.getAuthorName(),
            authorEmail,
            LocalDateTime.now(clock)));

    // メンション指定がある場合はメンション通知イベントを発行（EVT-BL-013）
    List<SnowflakeId> mentionedEmployeeIds = distinctMentionedIds(command);
    if (!mentionedEmployeeIds.isEmpty()) {
      eventPublisher.publishEvent(
          new MentionNotificationSent(
              command.getBacklogItemId(),
              saved.getId(),
              command.getAuthorEmployeeId(),
              command.getAuthorName(),
              mentionedEmployeeIds,
              LocalDateTime.now(clock)));
    }

    return saved.getId();
  }

  /** メンション先IDの重複を取り除きます（未指定の場合は空リスト）。 */
  private List<SnowflakeId> distinctMentionedIds(AddBacklogItemCommentCommand command) {
    if (command.getMentionedEmployeeIds() == null) {
      return List.of();
    }
    return command.getMentionedEmployeeIds().stream().distinct().toList();
  }

  /** コメント投稿者をコメント参加者として記録します（未記録の場合のみ）。 */
  private void recordParticipantIfAbsent(AddBacklogItemCommentCommand command, String authorEmail) {
    if (command.getAuthorEmployeeId() != null
        && !commentParticipantSubsetRepository.existsByBacklogItemIdAndEmployeeId(
            command.getBacklogItemId(), command.getAuthorEmployeeId())) {
      commentParticipantSubsetRepository.save(
          CommentParticipantSubset.of(
              snowflakeIdGenerator.nextIdValue(),
              command.getBacklogItemId(),
              command.getAuthorEmployeeId(),
              command.getAuthorName(),
              authorEmail,
              LocalDateTime.now(clock)));
    }
  }
}
