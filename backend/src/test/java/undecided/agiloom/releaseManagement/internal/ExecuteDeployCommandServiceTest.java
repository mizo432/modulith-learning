package undecided.agiloom.releaseManagement.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.invocation.Invocation;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.releaseManagement.spi.DeployExecuted;
import undecided.agiloom.releaseManagement.spi.DeployResult;
import undecided.agiloom.releaseManagement.spi.DeployResultStatus;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanStatus;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * デプロイ実行コマンドサービスの単体テスト（UC-AD-007）。
 *
 * <p>判定の順序は 計画の存在（404）→ 権限（開発者のみ、403）→ ES-04 への依頼 → 登録 → EVT-AD-005 とする
 * （docs/plans/issue-780-plan.md）。拒否した場合と ES-04 が失敗した場合は、登録もイベント発行もしないことを確かめる。
 *
 * <p>開始日時は ES-04 に依頼する前の時刻、終了日時は ES-04 から結果を受け取った後の時刻とするため、ES-04 の呼び出しで時計を進める
 * {@link SteppingClock} を使う。保存の方法（save / saveAndFlush）は実装に任せ、保存がちょうど 1 回であることを確かめる。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("デプロイ実行コマンドサービスの単体テスト（UC-AD-007）")
class ExecuteDeployCommandServiceTest {

  // 計画 ID・プロダクト ID・計画の作成者・操作者・デプロイ結果 ID の取り違えを検出できるよう、すべて別の値にする
  private static final SnowflakeId RELEASE_PLAN_ID = SnowflakeId.of(9001L);
  private static final SnowflakeId PRODUCT_ID = SnowflakeId.of(1001L);
  private static final SnowflakeId PLAN_CREATED_BY = SnowflakeId.of(7001L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(8003L);
  private static final SnowflakeId DEPLOY_RESULT_ID = SnowflakeId.of(9201L);

  private static final String RELEASE_NAME = "2027年1月リリース";
  private static final String TARGET_VERSION = "1.2.0";
  private static final LocalDate PLANNED_DATE = LocalDate.of(2027, 1, 15);
  private static final LocalDateTime PLAN_CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);

  private static final String ENVIRONMENT = "ステージング";
  private static final String DEPLOY_VERSION = "1.2.0-rc1";
  private static final String ROLLBACK_PROCEDURE = "1.1.0 のイメージを再デプロイする";
  private static final String ERROR_MESSAGE = "ヘルスチェックがタイムアウトした";

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime BEFORE_DEPLOY = LocalDateTime.of(2026, 12, 14, 10, 0);
  private static final LocalDateTime AFTER_DEPLOY = LocalDateTime.of(2026, 12, 14, 10, 7);

  private static final Set<String> SAVE_METHODS = Set.of("save", "saveAndFlush");

  /** ES-04 の呼び出しの前後で別の時刻を返す時計。 */
  private static final class SteppingClock extends Clock {
    private Instant now = BEFORE_DEPLOY.atZone(ZONE).toInstant();

    void advanceToAfterDeploy() {
      now = AFTER_DEPLOY.atZone(ZONE).toInstant();
    }

    @Override
    public ZoneId getZone() {
      return ZONE;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Instant instant() {
      return now;
    }
  }

  @Mock private ReleasePlanRepository releasePlanRepository;
  @Mock private DeployResultRepository deployResultRepository;
  @Mock private ReleasePlanningRoleCheck releasePlanningRoleCheck;
  @Mock private DeployPipelineClient deployPipelineClient;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;
  @Mock private ApplicationEventPublisher eventPublisher;

  private SteppingClock clock;
  private ExecuteDeployCommandService service;

  @BeforeEach
  void setUp() {
    clock = new SteppingClock();
    service =
        new ExecuteDeployCommandService(
            releasePlanRepository,
            deployResultRepository,
            releasePlanningRoleCheck,
            deployPipelineClient,
            snowflakeIdGenerator,
            eventPublisher,
            clock);
  }

  private static ReleasePlan existingPlan() {
    return ReleasePlan.plan(
        RELEASE_PLAN_ID,
        PRODUCT_ID,
        RELEASE_NAME,
        TARGET_VERSION,
        PLANNED_DATE,
        null,
        PLAN_CREATED_BY,
        PLAN_CREATED_AT);
  }

  private static ExecuteDeployCommand command(@Nullable String rollbackProcedure) {
    return new ExecuteDeployCommand(
        RELEASE_PLAN_ID, ENVIRONMENT, DEPLOY_VERSION, rollbackProcedure, ACTOR_ID);
  }

  private static ExecuteDeployCommand command() {
    return command(ROLLBACK_PROCEDURE);
  }

  private ReleasePlan givenPlanExists() {
    ReleasePlan plan = existingPlan();
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.of(plan));
    return plan;
  }

  private void givenActorIsDeveloper(boolean developer) {
    when(releasePlanningRoleCheck.isDeveloper(PRODUCT_ID, ACTOR_ID)).thenReturn(developer);
  }

  /** ES-04 が指定した結果を返す。呼ばれた時点で時計を進める。 */
  private void givenPipelineReturns(DeployResultStatus status, @Nullable String errorMessage) {
    when(deployPipelineClient.deploy(any(), any(), any(), any()))
        .thenAnswer(
            invocation -> {
              clock.advanceToAfterDeploy();
              return new DeployPipelineResult(status, errorMessage);
            });
  }

  private void givenSaveReturnsArgument() {
    lenient().when(deployResultRepository.save(any())).thenAnswer(i -> i.getArgument(0));
    lenient().when(deployResultRepository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
  }

  private ReleasePlan givenExecutable(DeployResultStatus status, @Nullable String errorMessage) {
    ReleasePlan plan = givenPlanExists();
    givenActorIsDeveloper(true);
    when(snowflakeIdGenerator.nextIdValue()).thenReturn(DEPLOY_RESULT_ID);
    givenPipelineReturns(status, errorMessage);
    givenSaveReturnsArgument();
    return plan;
  }

  private List<Invocation> saveInvocations() {
    return mockingDetails(deployResultRepository).getInvocations().stream()
        .filter(invocation -> SAVE_METHODS.contains(invocation.getMethod().getName()))
        .toList();
  }

  /** ちょうど 1 回保存したデプロイ結果を返す。 */
  private DeployResult savedResult() {
    List<Invocation> saves = saveInvocations();
    assertThat(saves).as("デプロイ結果の保存はちょうど 1 回").hasSize(1);
    return saves.get(0).getArgument(0);
  }

  private DeployExecuted publishedEvent() {
    ArgumentCaptor<DeployExecuted> captor = ArgumentCaptor.forClass(DeployExecuted.class);
    verify(eventPublisher).publishEvent(captor.capture());
    return captor.getValue();
  }

  private void assertNothingSavedOrPublished() {
    assertThat(saveInvocations()).isEmpty();
    verifyNoInteractions(eventPublisher);
  }

  // ---- 正常系（基本フロー3〜6、後置条件） ----

  @Test
  @DisplayName("開発者が実行したとき、ES-04に計画ID・環境・バージョン・ロールバック手順で依頼する（基本フロー4）")
  void shouldRequestDeployToPipeline() {
    givenExecutable(DeployResultStatus.SUCCESS, null);

    service.execute(command());

    verify(deployPipelineClient)
        .deploy(RELEASE_PLAN_ID, ENVIRONMENT, DEPLOY_VERSION, ROLLBACK_PROCEDURE);
  }

  @Test
  @DisplayName("ES-04が成功を返したとき、Snowflake IDで採番し、計画に関連付けた成功のデプロイ結果を1件保存してIDを返す（基本フロー5〜6）")
  void shouldSaveSucceededResult() {
    givenExecutable(DeployResultStatus.SUCCESS, null);

    SnowflakeId id = service.execute(command());

    assertThat(id).isEqualTo(DEPLOY_RESULT_ID);
    DeployResult saved = savedResult();
    assertThat(saved.getId()).isEqualTo(DEPLOY_RESULT_ID);
    assertThat(saved.getReleasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(saved.getEnvironment()).isEqualTo(ENVIRONMENT);
    assertThat(saved.getDeployVersion()).isEqualTo(DEPLOY_VERSION);
    assertThat(saved.getRollbackProcedure()).isEqualTo(ROLLBACK_PROCEDURE);
    assertThat(saved.getExecutedBy()).isEqualTo(ACTOR_ID);
    assertThat(saved.getStatus()).isEqualTo(DeployResultStatus.SUCCESS);
    assertThat(saved.getErrorMessage()).isNull();
  }

  @Test
  @DisplayName("開始日時はES-04に依頼する前の時刻、終了日時・更新日時は結果を受け取った後の時刻になる（INF-AD-03 開始・終了日時）")
  void shouldRecordStartAndFinishTimesAroundPipelineCall() {
    givenExecutable(DeployResultStatus.SUCCESS, null);

    service.execute(command());

    DeployResult saved = savedResult();
    assertThat(saved.getStartedAt()).isEqualTo(BEFORE_DEPLOY);
    assertThat(saved.getCreatedAt()).isEqualTo(BEFORE_DEPLOY);
    assertThat(saved.getFinishedAt()).isEqualTo(AFTER_DEPLOY);
    assertThat(saved.getUpdatedAt()).isEqualTo(AFTER_DEPLOY);
  }

  @Test
  @DisplayName("ES-04が失敗を返したとき、失敗とエラーメッセージを記録して保存する")
  void shouldSaveFailedResult() {
    givenExecutable(DeployResultStatus.FAILED, ERROR_MESSAGE);

    service.execute(command());

    DeployResult saved = savedResult();
    assertThat(saved.getStatus()).isEqualTo(DeployResultStatus.FAILED);
    assertThat(saved.getErrorMessage()).isEqualTo(ERROR_MESSAGE);
    assertThat(saved.getFinishedAt()).isEqualTo(AFTER_DEPLOY);
  }

  @Test
  @DisplayName("ES-04がロールバックを返したとき、失敗を経てロールバックとして記録し、エラーメッセージを残す（失敗→ロールバック）")
  void shouldSaveRolledBackResult() {
    givenExecutable(DeployResultStatus.ROLLBACK, ERROR_MESSAGE);

    service.execute(command());

    DeployResult saved = savedResult();
    assertThat(saved.getStatus()).isEqualTo(DeployResultStatus.ROLLBACK);
    assertThat(saved.getErrorMessage()).isEqualTo(ERROR_MESSAGE);
    assertThat(saved.getFinishedAt()).isEqualTo(AFTER_DEPLOY);
  }

  @Test
  @DisplayName("ES-04がデプロイ中を返したとき、デプロイ中のまま終了日時なしで記録する（初期状態）")
  void shouldSaveDeployingResult() {
    givenExecutable(DeployResultStatus.DEPLOYING, null);

    service.execute(command());

    DeployResult saved = savedResult();
    assertThat(saved.getStatus()).isEqualTo(DeployResultStatus.DEPLOYING);
    assertThat(saved.getFinishedAt()).isNull();
    assertThat(saved.getStartedAt()).isEqualTo(BEFORE_DEPLOY);
  }

  @Test
  @DisplayName("ロールバック手順を省略したとき、ES-04にはnullで依頼し、未入力（null）として保存する（INF-AD-03 任意）")
  void shouldAcceptMissingRollbackProcedure() {
    givenExecutable(DeployResultStatus.SUCCESS, null);

    service.execute(command(null));

    verify(deployPipelineClient).deploy(RELEASE_PLAN_ID, ENVIRONMENT, DEPLOY_VERSION, null);
    assertThat(savedResult().getRollbackProcedure()).isNull();
  }

  @Test
  @DisplayName("権限は保存済みの計画のプロダクトIDと操作者で、開発者かどうかを判定する（BUC-AD-03 制約2）")
  void shouldCheckDeveloperWithStoredProductId() {
    givenExecutable(DeployResultStatus.SUCCESS, null);

    service.execute(command());

    verify(releasePlanningRoleCheck).isDeveloper(PRODUCT_ID, ACTOR_ID);
  }

  @Test
  @DisplayName("処理は 計画の取得 → 開発者の判定 → ES-04への依頼 → 保存 → DeployExecutedの発行 の順で行う（後置条件: 登録の後に発行）")
  void shouldPublishAfterSave() {
    givenExecutable(DeployResultStatus.SUCCESS, null);
    List<Integer> saveCountsAtPublish = new ArrayList<>();
    doAnswer(
            invocation -> {
              saveCountsAtPublish.add(saveInvocations().size());
              return null;
            })
        .when(eventPublisher)
        .publishEvent(any(Object.class));

    service.execute(command());

    InOrder order = inOrder(releasePlanRepository, releasePlanningRoleCheck, deployPipelineClient);
    order.verify(releasePlanRepository).findById(RELEASE_PLAN_ID);
    order.verify(releasePlanningRoleCheck).isDeveloper(PRODUCT_ID, ACTOR_ID);
    order.verify(deployPipelineClient).deploy(any(), any(), any(), any());
    // 保存の方法（save / saveAndFlush）を固定しないため、発行した時点ですでに保存が 1 回済んでいたかで順序を確かめる
    assertThat(saveCountsAtPublish).containsExactly(1);
  }

  @Test
  @DisplayName("DeployExecuted（EVT-AD-005）を1回だけ発行し、保存した値（ID・計画ID・環境・バージョン・状態・実行者・開始・終了日時）を持つ")
  void shouldPublishSavedValues() {
    givenExecutable(DeployResultStatus.FAILED, ERROR_MESSAGE);

    service.execute(command());

    DeployExecuted event = publishedEvent();
    DeployResult saved = savedResult();
    assertThat(event.deployResultId()).isEqualTo(DEPLOY_RESULT_ID);
    assertThat(event.releasePlanId()).isEqualTo(RELEASE_PLAN_ID);
    assertThat(event.environment()).isEqualTo(ENVIRONMENT);
    assertThat(event.deployVersion()).isEqualTo(DEPLOY_VERSION);
    assertThat(event.status()).isEqualTo(DeployResultStatus.FAILED);
    assertThat(event.executedBy()).isEqualTo(ACTOR_ID);
    assertThat(event.startedAt()).isEqualTo(saved.getStartedAt()).isEqualTo(BEFORE_DEPLOY);
    assertThat(event.finishedAt()).isEqualTo(saved.getFinishedAt()).isEqualTo(AFTER_DEPLOY);
  }

  @Test
  @DisplayName("デプロイを実行しても、リリース計画の状態は変えない（docs/plans/issue-780-plan.md D1）")
  void shouldNotChangeReleasePlanStatus() {
    ReleasePlan plan = givenExecutable(DeployResultStatus.SUCCESS, null);

    service.execute(command());

    assertThat(plan.getStatus()).isEqualTo(ReleasePlanStatus.PLANNED);
    verify(releasePlanRepository, never()).save(any());
  }

  // ---- 拒否（前置条件・権限） ----

  @Test
  @DisplayName("計画が存在しないとき、EntityNotFoundExceptionとなり、権限の判定・ES-04への依頼・保存・イベント発行をしない（前置条件）")
  void shouldRejectWhenReleasePlanNotFound() {
    when(releasePlanRepository.findById(RELEASE_PLAN_ID)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(EntityNotFoundException.class);
    verifyNoInteractions(releasePlanningRoleCheck, deployPipelineClient);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("操作者が開発者でないとき、権限エラーとなり、ES-04への依頼・保存・イベント発行をしない（BUC-AD-03 制約2）")
  void shouldRejectWhenActorIsNotDeveloper() {
    givenPlanExists();
    givenActorIsDeveloper(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(ReleasePlanPermissionDeniedException.class);
    verifyNoInteractions(deployPipelineClient);
    assertNothingSavedOrPublished();
  }

  @Test
  @DisplayName("POとしては許可される（PO または開発者の判定が true）が開発者ではない操作者も、権限エラーとする（PO を許す判定を流用しない）")
  void shouldRejectProductOwnerWhoIsNotDeveloper() {
    givenPlanExists();
    lenient()
        .when(releasePlanningRoleCheck.isProductOwnerOrDeveloper(PRODUCT_ID, ACTOR_ID))
        .thenReturn(true);
    givenActorIsDeveloper(false);

    assertThatThrownBy(() -> service.execute(command()))
        .isInstanceOf(ReleasePlanPermissionDeniedException.class);
    verifyNoInteractions(deployPipelineClient);
    assertNothingSavedOrPublished();
  }

  // ---- ES-04 の失敗（代替フロー4a） ----

  @Test
  @DisplayName("ES-04への依頼が失敗したとき、DeployPipelineExceptionをそのまま伝え、デプロイ結果を保存せずイベントも発行しない（代替フロー4a）")
  void shouldNotRegisterWhenPipelineFails() {
    givenPlanExists();
    givenActorIsDeveloper(true);
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(DEPLOY_RESULT_ID);
    DeployPipelineException failure = new DeployPipelineException("ES-04 API connection failed");
    when(deployPipelineClient.deploy(any(), any(), any(), any())).thenThrow(failure);

    assertThatThrownBy(() -> service.execute(command())).isSameAs(failure);
    assertNothingSavedOrPublished();
  }
}
