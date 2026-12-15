package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.agiloom.releaseManagement.spi.RetrospectiveRecorded;
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprint;
import undecided.agiloom.releaseManagement.spi.RetrospectiveTargetSprintQuery;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * レトロスペクティブ記録コマンドサービス（UC-AD-017）。
 *
 * <p>既存のスプリントにレトロスペクティブ（INF-AD-08）を記録済で登録し、EVT-AD-011（{@link RetrospectiveRecorded}）を発行する。
 * 記録できるのはスプリントが属するプロダクトのいずれかのチームの SM または開発者のみ（UC-AD-017 関連アクター ACT-03・ACT-04、
 * BUC-AD-08）で、1 つのスプリントにレトロスペクティブは 1 つだけ（INF-AD-08 単一性）。スプリントは sprintExecution の情報のため、
 * spi のポート（{@link RetrospectiveTargetSprintQuery}）で照会する。
 */
@Service
@Transactional
class RecordRetrospectiveCommandService {

  private final RetrospectiveTargetSprintQuery retrospectiveTargetSprintQuery;
  private final RetrospectiveRepository retrospectiveRepository;
  private final ReleasePlanningRoleCheck releasePlanningRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  RecordRetrospectiveCommandService(
      RetrospectiveTargetSprintQuery retrospectiveTargetSprintQuery,
      RetrospectiveRepository retrospectiveRepository,
      ReleasePlanningRoleCheck releasePlanningRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.retrospectiveTargetSprintQuery = retrospectiveTargetSprintQuery;
    this.retrospectiveRepository = retrospectiveRepository;
    this.releasePlanningRoleCheck = releasePlanningRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * レトロスペクティブを記録する。判定はスプリントの存在（404）→ 権限（403）→ 単一性（409）→ ドメインの入力規則（400）の順で
   * 行う。権限の判定にはスプリントのプロダクトを使い、権限のない操作者にレトロスペクティブの有無を明かさない。
   *
   * @param command 記録内容
   * @return 登録したレトロスペクティブの ID
   * @throws EntityNotFoundException スプリントが存在しない（論理削除済みを含む）場合
   * @throws ReleasePlanPermissionDeniedException 操作者がスプリントのプロダクトの SM または開発者でない場合
   * @throws IllegalStateException スプリントにレトロスペクティブがすでにある場合（同時の記録による一意制約違反を含む）
   * @throws IllegalArgumentException Keep・Problem・Try がすべて未入力の場合、最大文字数を超える項目がある場合、または参加者数が
   *     下限を下回る場合
   */
  public SnowflakeId execute(RecordRetrospectiveCommand command) {
    SnowflakeId sprintId = command.sprintId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    RetrospectiveTargetSprint sprint =
        retrospectiveTargetSprintQuery
            .findById(sprintId)
            .orElseThrow(() -> NotFoundExceptions.sprint(sprintId));
    ReleasePlanningPermissions.requireScrumMasterOrDeveloper(
        releasePlanningRoleCheck, sprint.productId(), actorEmployeeId, "record a retrospective");
    if (retrospectiveRepository.existsBySprintId(sprintId)) {
      throw alreadyExists(sprintId, null);
    }

    Retrospective saved =
        saveDetectingConcurrentRecording(
            Retrospective.record(
                snowflakeIdGenerator.nextIdValue(),
                sprintId,
                command.heldAt(),
                command.keep(),
                command.problem(),
                command.tryItem(),
                command.participantCount(),
                actorEmployeeId,
                LocalDateTime.now(clock)));

    eventPublisher.publishEvent(
        new RetrospectiveRecorded(
            saved.getId(),
            saved.getSprintId(),
            saved.getHeldAt(),
            saved.getKeep(),
            saved.getProblem(),
            saved.getTryItem(),
            saved.getCreatedBy(),
            saved.getCreatedAt()));
    return saved.getId();
  }

  /**
   * レトロスペクティブを保存し、その場で DB に反映する。同じスプリントへの同時の記録は一意制約（uk_retrospectives_sprint）の違反と
   * して flush のときに検出し、単一性の違反（409）に変換する。DB のメッセージは応答に含めない。
   */
  private Retrospective saveDetectingConcurrentRecording(Retrospective retrospective) {
    try {
      return retrospectiveRepository.saveAndFlush(retrospective);
    } catch (DataIntegrityViolationException e) {
      throw alreadyExists(retrospective.getSprintId(), e);
    }
  }

  private static IllegalStateException alreadyExists(
      SnowflakeId sprintId, @Nullable Throwable cause) {
    return new IllegalStateException(
        "Retrospective already exists: sprint " + sprintId.value(), cause);
  }
}
