package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.HypothesisVerification;
import undecided.agiloom.releaseManagement.spi.HypothesisVerified;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 仮説検証コマンドサービス（UC-AD-013）。
 *
 * <p>既存のリリース計画（INF-AD-01）に仮説検証（INF-AD-06）を登録し、EVT-AD-009（{@link HypothesisVerified}）を発行する。
 * 記録できるのは計画が属するプロダクトのいずれかのチームの PO または開発者のみ（BUC-AD-06 制約2）で、同じ計画の中で仮説名は一意
 * （INF-AD-06 同一性、docs/plans/issue-786-plan.md H5）。
 */
@Service
@Transactional
class VerifyHypothesisCommandService {

  private final ReleasePlanRepository releasePlanRepository;
  private final HypothesisVerificationRepository hypothesisVerificationRepository;
  private final ReleasePlanningRoleCheck releasePlanningRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  VerifyHypothesisCommandService(
      ReleasePlanRepository releasePlanRepository,
      HypothesisVerificationRepository hypothesisVerificationRepository,
      ReleasePlanningRoleCheck releasePlanningRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.releasePlanRepository = releasePlanRepository;
    this.hypothesisVerificationRepository = hypothesisVerificationRepository;
    this.releasePlanningRoleCheck = releasePlanningRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 仮説検証を記録する。判定は計画の存在（404）→ 権限（403）→ 同一性（409）の順で行う。権限の判定には保存済みの計画の
   * プロダクトを使い、権限のない操作者に同じ仮説名の有無を明かさない。
   *
   * @param command 記録内容
   * @return 登録した仮説検証の ID
   * @throws EntityNotFoundException リリース計画が存在しない場合
   * @throws ReleasePlanPermissionDeniedException 操作者が計画のプロダクトの PO でも開発者でもない場合
   * @throws IllegalStateException 計画に同じ仮説名の仮説検証がすでにある場合（同時の記録による一意制約違反を含む）
   * @throws IllegalArgumentException 入力がドメインの規則に反する場合（空白、最大文字数の超過）
   */
  public SnowflakeId execute(VerifyHypothesisCommand command) {
    SnowflakeId releasePlanId = command.releasePlanId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    ReleasePlan plan = ReleasePlanLookup.getExisting(releasePlanRepository, releasePlanId);
    ReleasePlanningPermissions.requireProductOwnerOrDeveloper(
        releasePlanningRoleCheck, plan.getProductId(), actorEmployeeId, "verify a hypothesis");
    if (hypothesisVerificationRepository.existsByReleasePlanIdAndHypothesisName(
        releasePlanId, command.hypothesisName())) {
      throw alreadyExists(releasePlanId, command.hypothesisName(), null);
    }

    HypothesisVerification saved =
        saveDetectingConcurrentRecord(
            HypothesisVerification.record(
                snowflakeIdGenerator.nextIdValue(),
                releasePlanId,
                command.hypothesisName(),
                command.hypothesisContent(),
                command.expectedResult(),
                command.verificationResult(),
                actorEmployeeId,
                LocalDateTime.now(clock)));

    eventPublisher.publishEvent(
        new HypothesisVerified(
            saved.getId(),
            saved.getReleasePlanId(),
            saved.getHypothesisName(),
            saved.getHypothesisContent(),
            saved.getExpectedResult(),
            saved.getVerificationResult(),
            saved.getStatus(),
            saved.getCreatedBy(),
            saved.getCreatedAt()));
    return saved.getId();
  }

  /**
   * 仮説検証を保存し、その場で DB に反映する。同じ計画・同じ仮説名の同時の記録は一意制約
   * （uk_hypothesis_verifications_plan_name）の違反として flush のときに検出し、同一性の違反（409）に変換する。DB のメッセージは
   * 応答に含めない。
   */
  private HypothesisVerification saveDetectingConcurrentRecord(
      HypothesisVerification verification) {
    try {
      return hypothesisVerificationRepository.saveAndFlush(verification);
    } catch (DataIntegrityViolationException e) {
      throw alreadyExists(verification.getReleasePlanId(), verification.getHypothesisName(), e);
    }
  }

  private static IllegalStateException alreadyExists(
      SnowflakeId releasePlanId, String hypothesisName, @Nullable Throwable cause) {
    return new IllegalStateException(
        "Hypothesis verification already exists: release plan "
            + releasePlanId.value()
            + ", hypothesis name "
            + hypothesisName,
        cause);
  }
}
