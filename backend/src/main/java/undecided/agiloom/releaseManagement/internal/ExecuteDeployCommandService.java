package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.DeployExecuted;
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * デプロイ実行コマンドサービス（UC-AD-007）。
 *
 * <p>ES-04（CI/CD パイプライン）にデプロイを依頼し、取得した結果をデプロイ結果（INF-AD-03）としてリリース計画（INF-AD-01）に
 * 関連付けて登録し、EVT-AD-005（{@link DeployExecuted}）を発行する。実行できるのは計画が属するプロダクトのいずれかのチームの
 * 開発者のみ（BUC-AD-03 制約2）。ES-04 に接続できない場合は何も登録しない（代替フロー4a）。リリース計画の状態は変えない
 * （docs/plans/issue-780-plan.md D1）。
 */
@Service
@Transactional
class ExecuteDeployCommandService {

  private final ReleasePlanRepository releasePlanRepository;
  private final DeployResultRepository deployResultRepository;
  private final ReleasePlanningRoleCheck releasePlanningRoleCheck;
  private final DeployPipelineClient deployPipelineClient;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  ExecuteDeployCommandService(
      ReleasePlanRepository releasePlanRepository,
      DeployResultRepository deployResultRepository,
      ReleasePlanningRoleCheck releasePlanningRoleCheck,
      DeployPipelineClient deployPipelineClient,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.releasePlanRepository = releasePlanRepository;
    this.deployResultRepository = deployResultRepository;
    this.releasePlanningRoleCheck = releasePlanningRoleCheck;
    this.deployPipelineClient = deployPipelineClient;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * デプロイを実行し、結果を登録する。判定は計画の存在（404）→ 権限（403）の順で行い、どちらかで拒否した場合は ES-04 に依頼しない。
   * 開始日時は依頼の前、終了日時は結果を受け取った後の時刻とする。
   *
   * @param command 実行内容
   * @return 登録したデプロイ結果の ID
   * @throws EntityNotFoundException リリース計画が存在しない場合
   * @throws ReleasePlanPermissionDeniedException 操作者が計画のプロダクトの開発者でない場合
   * @throws DeployPipelineException ES-04 への依頼や、その応答に失敗した場合
   * @throws IllegalArgumentException 環境・バージョンが空白の場合、または最大文字数を超える項目がある場合
   */
  public SnowflakeId execute(ExecuteDeployCommand command) {
    SnowflakeId releasePlanId = command.releasePlanId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    ReleasePlan plan = ReleasePlanLookup.getExisting(releasePlanRepository, releasePlanId);
    ReleasePlanningPermissions.requireDeveloper(
        releasePlanningRoleCheck, plan.getProductId(), actorEmployeeId, "execute a deploy");

    LocalDateTime startedAt = LocalDateTime.now(clock);
    DeployPipelineResult pipelineResult =
        deployPipelineClient.deploy(
            releasePlanId,
            command.environment(),
            command.deployVersion(),
            command.rollbackProcedure());
    DeployResult result =
        DeployResult.start(
            snowflakeIdGenerator.nextIdValue(),
            releasePlanId,
            command.environment(),
            command.deployVersion(),
            command.rollbackProcedure(),
            actorEmployeeId,
            startedAt);
    applyPipelineResult(result, pipelineResult, LocalDateTime.now(clock));
    DeployResult saved = deployResultRepository.save(result);

    eventPublisher.publishEvent(
        new DeployExecuted(
            saved.getId(),
            saved.getReleasePlanId(),
            saved.getEnvironment(),
            saved.getDeployVersion(),
            saved.getStatus(),
            saved.getExecutedBy(),
            saved.getStartedAt(),
            saved.getFinishedAt()));
    return saved.getId();
  }

  /**
   * ES-04 の結果に合わせてデプロイ結果を遷移させる。ロールバックは失敗からだけ遷移できるため、失敗を経てロールバックにする。デプロイ中は
   * そのまま（初期状態）にする。
   */
  private static void applyPipelineResult(
      DeployResult result, DeployPipelineResult pipelineResult, LocalDateTime finishedAt) {
    switch (pipelineResult.status()) {
      case DEPLOYING -> {
        // ES-04 がまだ終えていないため、初期状態のまま記録する
      }
      case SUCCESS -> result.succeed(finishedAt);
      case FAILED -> result.fail(pipelineResult.errorMessage(), finishedAt);
      case ROLLBACK -> {
        result.fail(pipelineResult.errorMessage(), finishedAt);
        result.rollback(finishedAt);
      }
    }
  }
}
