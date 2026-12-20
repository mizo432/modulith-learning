package undecided.agiloom.qualityVerification.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDone;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneCriterion;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneUpdated;
import undecided.agiloom.qualityVerification.spi.QualityVerificationRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Definition of Done 更新コマンドサービス（UC-QL-002 Definition of Doneを更新する）。
 *
 * <p>スクラムチームの既存の DoD（INF-QL-01）の完成基準の項目を入力どおりに置き換えて保存し、EVT-QL-002（{@link DefinitionOfDoneUpdated}）
 * を発行する。更新できるのはチームの SM と開発者のみ（関連アクター ACT-03・ACT-04）。同時の更新は version の楽観ロックで検出し、
 * {@link org.springframework.dao.OptimisticLockingFailureException} のまま伝える（docs/plans/issue-1034-plan.md D5）。
 */
@Service
@Transactional
class UpdateDefinitionOfDoneCommandService {

  private final DefinitionOfDoneRepository definitionOfDoneRepository;
  private final QualityVerificationRoleCheck qualityVerificationRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  UpdateDefinitionOfDoneCommandService(
      DefinitionOfDoneRepository definitionOfDoneRepository,
      QualityVerificationRoleCheck qualityVerificationRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.definitionOfDoneRepository = definitionOfDoneRepository;
    this.qualityVerificationRoleCheck = qualityVerificationRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * DoD を更新する。判定は権限（403）→ DoD があること（404）→ 入力の規則（400）の順で行い、権限のない操作者に DoD の有無を明かさない
   * （D2）。項目が更新前と同じでも、更新として保存しイベントを発行する（D8）。
   *
   * @param command 更新内容
   * @return 保存した DoD
   * @throws QualityVerificationPermissionDeniedException 操作者がチームの SM でも開発者でもない場合（チームが存在しない場合、チームの
   *     プロダクトが論理削除済みの場合を含む）
   * @throws DefinitionOfDoneNotFoundException チームに DoD が定義されていない場合
   * @throws IllegalArgumentException 入力がドメインの規則に反する場合（項目なし、空白、最大文字数）
   */
  public DefinitionOfDone execute(UpdateDefinitionOfDoneCommand command) {
    SnowflakeId scrumTeamId = command.scrumTeamId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    QualityVerificationPermissions.requireScrumMasterOrDeveloper(
        qualityVerificationRoleCheck, scrumTeamId, actorEmployeeId, "update the definition of done");
    DefinitionOfDone definition =
        definitionOfDoneRepository
            .findByScrumTeamId(scrumTeamId)
            .orElseThrow(
                () ->
                    new DefinitionOfDoneNotFoundException(
                        "Definition of done not found: team " + scrumTeamId.value()));

    List<DefinitionOfDoneCriterion> criteria =
        DefinitionOfDoneCriterionInputs.toCriteria(command.criteria(), snowflakeIdGenerator);
    definition.updateCriteria(criteria, LocalDateTime.now(clock));
    DefinitionOfDone saved = definitionOfDoneRepository.saveAndFlush(definition);

    eventPublisher.publishEvent(
        new DefinitionOfDoneUpdated(
            saved.getId(),
            saved.getScrumTeamId(),
            saved.getCriteria().stream().map(DefinitionOfDoneCriterion::getContent).toList(),
            actorEmployeeId,
            saved.getUpdatedAt()));
    return saved;
  }
}
