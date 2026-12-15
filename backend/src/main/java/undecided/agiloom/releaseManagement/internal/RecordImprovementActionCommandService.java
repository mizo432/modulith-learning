package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.agiloom.releaseManagement.spi.ImprovementActionRecorded;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprint;
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprintQuery;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 改善アクション記録コマンドサービス（UC-AD-019）。
 *
 * <p>既存のレトロスペクティブに改善アクション（INF-AD-09）を未着手で登録し、EVT-AD-012（{@link ImprovementActionRecorded}）を
 * 発行する。記録できるのは、レトロスペクティブのスプリントが属するプロダクトのいずれかのチームの SM または開発者のみ（UC-AD-019
 * 関連アクター ACT-03・ACT-04、BUC-AD-08 制約2）。改善アクションにはプロダクトがないため、権限の判定に使うプロダクトはレトロスペク
 * ティブ → スプリント（spi のポート {@link RetrospectiveTargetSprintQuery}）の順に辿って得る（docs/plans/issue-792-plan.md R3）。
 */
@Service
@Transactional
class RecordImprovementActionCommandService {

  private final RetrospectiveRepository retrospectiveRepository;
  private final RetrospectiveTargetSprintQuery retrospectiveTargetSprintQuery;
  private final ImprovementActionRepository improvementActionRepository;
  private final ReleasePlanningRoleCheck releasePlanningRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  RecordImprovementActionCommandService(
      RetrospectiveRepository retrospectiveRepository,
      RetrospectiveTargetSprintQuery retrospectiveTargetSprintQuery,
      ImprovementActionRepository improvementActionRepository,
      ReleasePlanningRoleCheck releasePlanningRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.retrospectiveRepository = retrospectiveRepository;
    this.retrospectiveTargetSprintQuery = retrospectiveTargetSprintQuery;
    this.improvementActionRepository = improvementActionRepository;
    this.releasePlanningRoleCheck = releasePlanningRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * 改善アクションを記録する。判定はレトロスペクティブの存在（404）→ スプリントの存在（404）→ 権限（403）→ 同一性（409）→
   * ドメインの入力規則（400）の順で行う。権限のない操作者に同じ改善アクションの有無を明かさない。
   *
   * @param command 記録内容
   * @return 登録した改善アクションの ID
   * @throws EntityNotFoundException レトロスペクティブ、またはそのスプリントが存在しない（論理削除済みを含む）場合
   * @throws ReleasePlanPermissionDeniedException 操作者がプロダクトの SM または開発者でない場合
   * @throws IllegalStateException 同じレトロスペクティブにアクション名・担当者・期限が同じ改善アクションがある場合（同時の記録による
   *     一意制約違反を含む）
   * @throws IllegalArgumentException アクション名・内容・担当者が空白だけの場合、または最大文字数を超える場合
   */
  public SnowflakeId execute(RecordImprovementActionCommand command) {
    SnowflakeId retrospectiveId = command.retrospectiveId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    Retrospective retrospective =
        retrospectiveRepository
            .findById(retrospectiveId)
            .orElseThrow(() -> NotFoundExceptions.retrospective(retrospectiveId));
    SnowflakeId sprintId = retrospective.getSprintId();
    RetrospectiveTargetSprint sprint =
        retrospectiveTargetSprintQuery
            .findById(sprintId)
            .orElseThrow(() -> NotFoundExceptions.sprint(sprintId));
    ReleasePlanningPermissions.requireScrumMasterOrDeveloper(
        releasePlanningRoleCheck,
        sprint.productId(),
        actorEmployeeId,
        "record an improvement action");
    if (improvementActionRepository.existsByRetrospectiveIdAndNameAndAssigneeAndDueDate(
        retrospectiveId, command.name(), command.assignee(), command.dueDate())) {
      throw alreadyExists(retrospectiveId, null);
    }

    ImprovementAction saved =
        saveDetectingConcurrentRecording(
            ImprovementAction.record(
                snowflakeIdGenerator.nextIdValue(),
                retrospectiveId,
                command.name(),
                command.content(),
                command.assignee(),
                command.dueDate(),
                actorEmployeeId,
                LocalDateTime.now(clock)));

    eventPublisher.publishEvent(
        new ImprovementActionRecorded(
            saved.getId(),
            saved.getRetrospectiveId(),
            saved.getName(),
            saved.getContent(),
            saved.getAssignee(),
            saved.getDueDate(),
            saved.getCreatedBy(),
            saved.getCreatedAt()));
    return saved.getId();
  }

  /**
   * 改善アクションを保存し、その場で DB に反映する。同じ改善アクションの同時の記録は一意制約（uk_improvement_actions_identity）の
   * 違反として flush のときに検出し、同一性の違反（409）に変換する。DB のメッセージは応答に含めない。
   */
  private ImprovementAction saveDetectingConcurrentRecording(ImprovementAction action) {
    try {
      return improvementActionRepository.saveAndFlush(action);
    } catch (DataIntegrityViolationException e) {
      throw alreadyExists(action.getRetrospectiveId(), e);
    }
  }

  private static IllegalStateException alreadyExists(
      SnowflakeId retrospectiveId, @Nullable Throwable cause) {
    return new IllegalStateException(
        "Improvement action with the same name, assignee and due date already exists: retrospective "
            + retrospectiveId.value(),
        cause);
  }
}
