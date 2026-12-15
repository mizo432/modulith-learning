package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.Feedback;
import undecided.agiloom.releaseManagement.spi.FeedbackCollected;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * フィードバック収集コマンドサービス（UC-AD-015）。
 *
 * <p>既存のリリース計画（INF-AD-01）にフィードバック（INF-AD-07）を登録し、EVT-AD-010（{@link FeedbackCollected}）を発行する。
 * 収集は ACT-01 従業員・ACT-02 PO の誰にも許し、チームに属さない従業員も含むため、プロダクトでの役割は判定しない（ログインの
 * 判定は API Gateway に任せる、docs/plans/issue-788-plan.md F1）。一意制約を持たないため（F8）、保存は flush を伴わない。
 */
@Service
@Transactional
class CollectFeedbackCommandService {

  private final ReleasePlanRepository releasePlanRepository;
  private final ReleaseFeedbackRepository releaseFeedbackRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  CollectFeedbackCommandService(
      ReleasePlanRepository releasePlanRepository,
      ReleaseFeedbackRepository releaseFeedbackRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.releasePlanRepository = releasePlanRepository;
    this.releaseFeedbackRepository = releaseFeedbackRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * フィードバックを収集する。判定は計画の存在（404）→ ドメインの入力規則（400）の順で行う。
   *
   * @param command 収集内容
   * @return 登録したフィードバックの ID
   * @throws EntityNotFoundException リリース計画が存在しない場合
   * @throws IllegalArgumentException 入力がドメインの規則に反する場合（空白、最大文字数の超過、コード値の形式）
   */
  public SnowflakeId execute(CollectFeedbackCommand command) {
    ReleasePlanLookup.getExisting(releasePlanRepository, command.releasePlanId());

    Feedback saved =
        releaseFeedbackRepository.save(
            Feedback.collect(
                snowflakeIdGenerator.nextIdValue(),
                command.releasePlanId(),
                command.userName(),
                command.content(),
                command.category(),
                command.importance(),
                LocalDateTime.now(clock)));

    eventPublisher.publishEvent(
        new FeedbackCollected(
            saved.getId(),
            saved.getReleasePlanId(),
            saved.getUserName(),
            saved.getContent(),
            saved.getCategory(),
            saved.getImportance(),
            saved.getCreatedAt()));
    return saved.getId();
  }
}
