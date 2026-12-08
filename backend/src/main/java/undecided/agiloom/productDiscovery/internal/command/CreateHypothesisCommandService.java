package undecided.agiloom.productDiscovery.internal.command;

import static undecided.agiloom.productDiscovery.internal.command.CommandPreconditions.blankToNull;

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
    String title = HypothesisInputs.checkTitle(command.getTitle());
    String verificationMethod =
        HypothesisInputs.checkVerificationMethod(command.getVerificationMethod());
    // 前置条件: 関連課題が既に存在すること
    if (!issueRepository.existsById(command.getIssueId())) {
      throw new EntityNotFoundException("Issue not found: " + command.getIssueId());
    }

    LocalDateTime now = LocalDateTime.now(clock);
    Hypothesis hypothesis =
        Hypothesis.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .issueId(command.getIssueId())
            .title(title)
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
