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
import undecided.agiloom.productDiscovery.internal.HypothesisRepository;
import undecided.agiloom.productDiscovery.internal.IssueRepository;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.agiloom.productDiscovery.spi.HypothesisCreated;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** 仮説作成コマンドサービス（UC-DIS-010）。 */
@Service
@Transactional
public class CreateHypothesisCommandService {

  private final HypothesisRepository hypothesisRepository;
  private final IssueRepository issueRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public CreateHypothesisCommandService(
      HypothesisRepository hypothesisRepository,
      IssueRepository issueRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.hypothesisRepository = hypothesisRepository;
    this.issueRepository = issueRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  public SnowflakeId execute(@NonNull CreateHypothesisCommand command) {
    if (command.getIssueId() == null) {
      throw new IllegalArgumentException("Hypothesis issueId must not be null");
    }
    // checkNonEmpty は null を素通しするため、必須項目の null は先に弾く
    if (command.getTitle() == null) {
      throw new IllegalArgumentException("Hypothesis title must not be null");
    }
    checkNonEmpty(
        command.getTitle(), () -> new IllegalArgumentException("Hypothesis title must not be empty"));
    checkMaxLength(command.getTitle(), Hypothesis.TITLE_MAX_LENGTH, "Hypothesis title");
    // 検証方法は UC-DIS-010 の制約で必須
    String verificationMethod = blankToNull(command.getVerificationMethod());
    if (verificationMethod == null) {
      throw new IllegalArgumentException("Hypothesis verificationMethod must not be blank");
    }
    checkMaxLength(
        verificationMethod,
        Hypothesis.VERIFICATION_METHOD_MAX_LENGTH,
        "Hypothesis verificationMethod");
    // 前置条件: 関連課題が既に存在すること
    if (!issueRepository.existsById(command.getIssueId())) {
      throw new EntityNotFoundException("Issue not found: " + command.getIssueId());
    }

    LocalDateTime now = LocalDateTime.now(clock);
    Hypothesis hypothesis =
        Hypothesis.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .issueId(command.getIssueId())
            .title(command.getTitle())
            .hypothesisContent(blankToNull(command.getHypothesisContent()))
            .verificationMethod(verificationMethod)
            // 作成時の状態は UNVERIFIED（項目辞書 2.5 の初期値）
            .status(HypothesisStatus.UNVERIFIED)
            .createdAt(now)
            .updatedAt(now)
            .build();

    Hypothesis saved = hypothesisRepository.save(hypothesis);
    eventPublisher.publishEvent(
        new HypothesisCreated(
            saved.getId(),
            saved.getIssueId(),
            saved.getTitle(),
            saved.getHypothesisContent(),
            saved.getVerificationMethod(),
            now));
    return saved.getId();
  }
}
