package undecided.agiloom.productDiscovery.internal.command;

import static com.github.mizo432.shared.common.precondition.StringPrecondition.checkNonEmpty;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.blankToNull;
import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.checkMaxLength;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.IssueRepository;
import undecided.agiloom.productDiscovery.internal.RequestRepository;
import undecided.agiloom.productDiscovery.spi.Request;
import undecided.agiloom.productDiscovery.spi.RequestRegistered;
import undecided.agiloom.productDiscovery.spi.RequestStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** 要望登録コマンドサービス（UC-DIS-013）。 */
@Service
@Transactional
public class RegisterRequestCommandService {

  private final RequestRepository requestRepository;
  private final IssueRepository issueRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public RegisterRequestCommandService(
      RequestRepository requestRepository,
      IssueRepository issueRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.requestRepository = requestRepository;
    this.issueRepository = issueRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull RegisterRequestCommand command) {
    if (command.getIssueId() == null) {
      throw new IllegalArgumentException("Request issueId must not be null");
    }
    // checkNonEmpty は null を素通しするため、必須項目の null は先に弾く
    if (command.getTitle() == null) {
      throw new IllegalArgumentException("Request title must not be null");
    }
    checkNonEmpty(
        command.getTitle(), () -> new IllegalArgumentException("Request title must not be empty"));
    checkMaxLength(command.getTitle(), Request.TITLE_MAX_LENGTH, "Request title");
    // 詳細は UC-DIS-013 の制約 1 で必須、制約 2 で 2000 文字以内
    String content = blankToNull(command.getContent());
    if (content == null) {
      throw new IllegalArgumentException("Request content must not be blank");
    }
    checkMaxLength(content, Request.CONTENT_MAX_LENGTH, "Request content");
    String submitter = blankToNull(command.getSubmitter());
    if (submitter != null) {
      checkMaxLength(submitter, Request.SUBMITTER_MAX_LENGTH, "Request submitter");
    }
    // 要望は課題に属する（物理データモデル request.issue_id NOT NULL）
    if (!issueRepository.existsById(command.getIssueId())) {
      throw new EntityNotFoundException("Issue not found: " + command.getIssueId());
    }

    LocalDateTime now = LocalDateTime.now(clock);
    Request request =
        Request.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .issueId(command.getIssueId())
            .title(command.getTitle())
            .content(content)
            .submitter(submitter)
            // 登録時の状態は NEW（項目辞書 2.7 の初期値）
            .status(RequestStatus.NEW)
            .createdAt(now)
            .updatedAt(now)
            .build();

    Request saved = requestRepository.save(request);
    eventPublisher.publishEvent(
        new RequestRegistered(
            saved.getId(),
            saved.getIssueId(),
            saved.getTitle(),
            saved.getContent(),
            saved.getSubmitter(),
            now));
    return saved.getId();
  }
}
