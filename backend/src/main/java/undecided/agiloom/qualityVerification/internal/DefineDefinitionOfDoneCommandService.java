package undecided.agiloom.qualityVerification.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDone;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneCriterion;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneDefined;
import undecided.agiloom.qualityVerification.spi.QualityVerificationRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Definition of Done 定義コマンドサービス（UC-QL-001 Definition of Doneを定義する）。
 *
 * <p>スクラムチームに DoD（INF-QL-01）を登録し、EVT-QL-001（{@link DefinitionOfDoneDefined}）を発行する。定義できるのはチームの SM と
 * 開発者のみ（関連アクター ACT-03・ACT-04）で、チームごとに 1 つだけ定義できる（docs/plans/issue-1033-plan.md D1）。
 */
@Service
@Transactional
class DefineDefinitionOfDoneCommandService {

  private final DefinitionOfDoneRepository definitionOfDoneRepository;
  private final QualityVerificationRoleCheck qualityVerificationRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  DefineDefinitionOfDoneCommandService(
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
   * DoD を定義する。判定は権限（403）→ 未定義であること（409）→ 入力の規則（400）の順で行い、権限のない操作者に定義済みかどうかを
   * 明かさない（D5）。
   *
   * @param command 定義内容
   * @return 保存した DoD
   * @throws QualityVerificationPermissionDeniedException 操作者がチームの SM でも開発者でもない場合（チームが存在しない場合、チームの
   *     プロダクトが論理削除済みの場合を含む）
   * @throws DefinitionOfDoneAlreadyDefinedException チームに DoD がすでに定義されている場合（同時の定義による一意制約違反を含む）
   * @throws IllegalArgumentException 入力がドメインの規則に反する場合（項目なし、空白、最大文字数）
   */
  public DefinitionOfDone execute(DefineDefinitionOfDoneCommand command) {
    SnowflakeId scrumTeamId = command.scrumTeamId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    if (!qualityVerificationRoleCheck.isScrumMasterOrDeveloperOfTeam(
        scrumTeamId, actorEmployeeId)) {
      throw new QualityVerificationPermissionDeniedException(
          "Only the scrum master or developers of the team can define the definition of done: team "
              + scrumTeamId.value());
    }
    if (definitionOfDoneRepository.existsByScrumTeamId(scrumTeamId)) {
      throw alreadyDefined(scrumTeamId, null);
    }

    DefinitionOfDone saved =
        saveDetectingConcurrentDefinition(
            DefinitionOfDone.define(
                snowflakeIdGenerator.nextIdValue(),
                scrumTeamId,
                command.title(),
                toCriteria(command.criteria()),
                actorEmployeeId,
                LocalDateTime.now(clock)));

    eventPublisher.publishEvent(
        new DefinitionOfDoneDefined(
            saved.getId(),
            saved.getScrumTeamId(),
            saved.getCriteria().stream().map(DefinitionOfDoneCriterion::getContent).toList(),
            saved.getCreatedBy(),
            saved.getCreatedAt()));
    return saved;
  }

  private List<DefinitionOfDoneCriterion> toCriteria(List<String> contents) {
    return contents.stream()
        .map(content -> DefinitionOfDoneCriterion.define(snowflakeIdGenerator.nextIdValue(), content))
        .toList();
  }

  /**
   * DoD を保存し、その場で DB に反映する。同じチームへの同時の定義は一意制約（uk_definitions_of_done_scrum_team）の違反として flush の
   * ときに検出し、未定義であることの違反（409）に変換する。DB のメッセージは応答に含めない（D6）。
   */
  private DefinitionOfDone saveDetectingConcurrentDefinition(DefinitionOfDone definition) {
    try {
      return definitionOfDoneRepository.saveAndFlush(definition);
    } catch (DataIntegrityViolationException e) {
      throw alreadyDefined(definition.getScrumTeamId(), e);
    }
  }

  private static DefinitionOfDoneAlreadyDefinedException alreadyDefined(
      SnowflakeId scrumTeamId, @Nullable Throwable cause) {
    return new DefinitionOfDoneAlreadyDefinedException(
        "Definition of done already defined: team " + scrumTeamId.value(), cause);
  }
}
