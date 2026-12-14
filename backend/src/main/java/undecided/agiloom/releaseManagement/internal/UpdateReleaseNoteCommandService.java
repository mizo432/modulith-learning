package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.agiloom.releaseManagement.spi.ReleaseNoteUpdated;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースノート更新コマンドサービス（UC-AD-005）。
 *
 * <p>リリース計画（INF-AD-01）のリリースノート（INF-AD-02）の変更内容・既知の問題・アップグレード手順を置き換え、EVT-AD-004
 * （{@link ReleaseNoteUpdated}）を発行する。更新できるのは計画が属するプロダクトのいずれかのチームの PO または開発者のみ
 * （BUC-AD-02 制約2）で、終端状態（公開）のリリースノートは更新できない（docs/plans/issue-778-plan.md C3）。
 */
@Service
@Transactional
class UpdateReleaseNoteCommandService {

  private final ReleasePlanRepository releasePlanRepository;
  private final ReleaseNoteRepository releaseNoteRepository;
  private final ReleasePlanningRoleCheck releasePlanningRoleCheck;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  UpdateReleaseNoteCommandService(
      ReleasePlanRepository releasePlanRepository,
      ReleaseNoteRepository releaseNoteRepository,
      ReleasePlanningRoleCheck releasePlanningRoleCheck,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.releasePlanRepository = releasePlanRepository;
    this.releaseNoteRepository = releaseNoteRepository;
    this.releasePlanningRoleCheck = releasePlanningRoleCheck;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * リリースノートを更新する。判定は計画の存在（404）→ 権限（403）→ リリースノートの存在（404）→ 終端状態（409）の順で行う。
   * 権限の判定には保存済みの計画のプロダクトを使い、権限のない操作者にリリースノートの有無を明かさない。
   *
   * @param command 更新内容
   * @return 更新したリリースノートの ID
   * @throws EntityNotFoundException リリース計画、またはそのリリースノートが存在しない場合
   * @throws ReleasePlanPermissionDeniedException 操作者が計画のプロダクトの PO または開発者でない場合
   * @throws IllegalStateException リリースノートが終端状態（公開）の場合、または同時の更新と競合した場合
   * @throws IllegalArgumentException 変更内容が空白の場合、または最大文字数を超える項目がある場合
   */
  public SnowflakeId execute(UpdateReleaseNoteCommand command) {
    SnowflakeId releasePlanId = command.releasePlanId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    ReleasePlan plan =
        releasePlanRepository
            .findById(releasePlanId)
            .orElseThrow(() -> NotFoundExceptions.releasePlan(releasePlanId));
    ReleasePlanningPermissions.requireProductOwnerOrDeveloper(
        releasePlanningRoleCheck, plan.getProductId(), actorEmployeeId, "update a release note");
    ReleaseNote note =
        releaseNoteRepository
            .findByReleasePlanId(releasePlanId)
            .orElseThrow(() -> NotFoundExceptions.releaseNoteOf(releasePlanId));

    note.update(
        command.changes(),
        command.knownIssues(),
        command.upgradeInstructions(),
        LocalDateTime.now(clock));
    ReleaseNote saved = saveDetectingConcurrentUpdate(note);

    eventPublisher.publishEvent(
        new ReleaseNoteUpdated(
            saved.getId(),
            releasePlanId,
            plan.getProductId(),
            plan.getName(),
            plan.getTargetVersion(),
            saved.getChanges(),
            saved.getKnownIssues(),
            saved.getUpgradeInstructions(),
            actorEmployeeId,
            saved.getUpdatedAt()));
    return saved.getId();
  }

  /**
   * リリースノートを保存し、その場で DB に反映する。同時の更新による version の競合（楽観ロックの失敗）は flush のときに検出し、
   * リリースノートの競合（409）に変換する。既存ハンドラーの計画用メッセージと、DB・ORM のメッセージは応答に含めない。
   */
  private ReleaseNote saveDetectingConcurrentUpdate(ReleaseNote note) {
    try {
      return releaseNoteRepository.saveAndFlush(note);
    } catch (OptimisticLockingFailureException e) {
      throw new IllegalStateException("Release note was updated by another request", e);
    }
  }
}
