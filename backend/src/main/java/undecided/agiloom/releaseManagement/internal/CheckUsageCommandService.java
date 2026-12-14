package undecided.agiloom.releaseManagement.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.Usage;
import undecided.agiloom.releaseManagement.spi.UsageChecked;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 利用状況確認コマンドサービス（UC-AD-009）。
 *
 * <p>ES-07（分析システム）から利用状況を取得し、利用状況（INF-AD-04）として登録して、EVT-AD-006（{@link UsageChecked}）を発行する。
 * ES-07 に接続できない場合は何も登録しない（代替フロー3a）。関連アクターの ACT-02・ACT-05 を満たすため、プロダクトでの役割は判定しない
 * （docs/plans/issue-782-plan.md W3）。
 */
@Service
@Transactional
class CheckUsageCommandService {

  private static final String DUPLICATE_MESSAGE =
      "Usage already exists for the same feature and measurement period";

  private final UsageRepository usageRepository;
  private final UsageAnalyticsClient usageAnalyticsClient;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  CheckUsageCommandService(
      UsageRepository usageRepository,
      UsageAnalyticsClient usageAnalyticsClient,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.usageRepository = usageRepository;
    this.usageAnalyticsClient = usageAnalyticsClient;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 利用状況を確認して登録する。判定は 入力（400）→ 重複（409）の順で行い、どちらかで拒否した場合は ES-07 に問い合わせない。ES-07 から
   * 取得できたら測定中から完了へ遷移させて保存する（docs/plans/issue-782-plan.md W5・W6）。
   *
   * @param command 確認内容
   * @return 登録した利用状況の ID
   * @throws IllegalArgumentException 機能名が空白・最大文字数超過の場合、測定期間の開始が終了より後の場合
   * @throws IllegalStateException 同じ機能名・測定期間の利用状況がすでにある場合
   * @throws UsageAnalyticsException ES-07 からの取得や、その応答に失敗した場合、または ES-07 の値が利用状況として記録できない場合
   */
  public SnowflakeId check(CheckUsageCommand command) {
    Usage usage =
        Usage.startMeasuring(
            snowflakeIdGenerator.nextIdValue(),
            command.featureName(),
            command.periodStart(),
            command.periodEnd(),
            LocalDateTime.now(clock));
    if (usageRepository.existsByFeatureNameAndPeriodStartAndPeriodEnd(
        command.featureName(), command.periodStart(), command.periodEnd())) {
      throw new IllegalStateException(DUPLICATE_MESSAGE);
    }

    UsageAnalyticsResult fetched =
        usageAnalyticsClient.fetchUsage(
            command.featureName(), command.periodStart(), command.periodEnd());
    completeWithFetched(usage, fetched);
    Usage saved = save(usage);

    eventPublisher.publishEvent(
        new UsageChecked(
            saved.getId(),
            saved.getFeatureName(),
            saved.getPeriodStart(),
            saved.getPeriodEnd(),
            saved.getUsageCount(),
            saved.getActiveUserCount(),
            saved.getAccessTrend()));
    return saved.getId();
  }

  /**
   * ES-07 から取得した値で測定を完了する。値の規則は {@link Usage#complete} だけが持ち、ES-07 の値がその規則に反した場合は利用者の入力の
   * 誤り（400）ではなく ES-07 の応答の誤りとして扱い、切り詰め・補正せず 502 にする（ES-07 制約「取得されたデータは正確に記録する」、
   * docs/plans/issue-782-plan.md）。
   *
   * @throws UsageAnalyticsException ES-07 の値が利用状況として記録できない場合
   */
  private void completeWithFetched(Usage usage, UsageAnalyticsResult fetched) {
    try {
      usage.complete(
          fetched.usageCount(),
          fetched.activeUserCount(),
          fetched.accessTrend(),
          fetched.averageUsageMinutes(),
          LocalDateTime.now(clock));
    } catch (IllegalArgumentException ex) {
      throw new UsageAnalyticsException("ES-07 API returned values that cannot be recorded", ex);
    }
  }

  /**
   * 保存して DB に反映する。事前の重複判定の後に同時の確認が先に登録した場合は一意制約（uk_usages_feature_period）に違反するため、
   * リリース計画用の既存の 409 の文言ではなく、利用状況の重複として扱う。
   */
  private Usage save(Usage usage) {
    try {
      return usageRepository.saveAndFlush(usage);
    } catch (DataIntegrityViolationException ex) {
      throw new IllegalStateException(DUPLICATE_MESSAGE, ex);
    }
  }
}
