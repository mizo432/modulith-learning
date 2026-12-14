package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.agiloom.releaseManagement.spi.ReleaseNoteCreated;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * リリースノート作成コマンドサービス（UC-AD-004）。
 *
 * <p>既存のリリース計画（INF-AD-01）にリリースノート（INF-AD-02）をドラフトで登録し、EVT-AD-003（{@link ReleaseNoteCreated}）を
 * 発行する。作成できるのは計画が属するプロダクトのいずれかのチームの PO または開発者のみ（BUC-AD-02 制約2）で、1 つの計画に
 * リリースノートは 1 つだけ（INF-AD-02 単一性）。
 */
@Service
@Transactional
class CreateReleaseNoteCommandService {

  private final ReleasePlanRepository releasePlanRepository;
  private final ReleaseNoteRepository releaseNoteRepository;
  private final ReleasePlanningRoleCheck releasePlanningRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  CreateReleaseNoteCommandService(
      ReleasePlanRepository releasePlanRepository,
      ReleaseNoteRepository releaseNoteRepository,
      ReleasePlanningRoleCheck releasePlanningRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.releasePlanRepository = releasePlanRepository;
    this.releaseNoteRepository = releaseNoteRepository;
    this.releasePlanningRoleCheck = releasePlanningRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * リリースノートを作成する。判定は計画の存在（404）→ 権限（403）→ 単一性（409）の順で行う。権限の判定には保存済みの計画の
   * プロダクトを使い、権限のない操作者にリリースノートの有無を明かさない。
   *
   * @param command 作成内容
   * @return 登録したリリースノートの ID
   * @throws EntityNotFoundException リリース計画が存在しない場合
   * @throws ReleasePlanPermissionDeniedException 操作者が計画のプロダクトの PO または開発者でない場合
   * @throws IllegalStateException 計画にリリースノートがすでにある場合（同時の作成による一意制約違反を含む）
   * @throws IllegalArgumentException 変更内容が空白の場合、または最大文字数を超える項目がある場合
   */
  public SnowflakeId execute(CreateReleaseNoteCommand command) {
    SnowflakeId releasePlanId = command.releasePlanId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    ReleasePlan plan =
        releasePlanRepository
            .findById(releasePlanId)
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Release plan not found: " + releasePlanId.value()));
    ReleasePlanningPermissions.requireProductOwnerOrDeveloper(
        releasePlanningRoleCheck, plan.getProductId(), actorEmployeeId, "create a release note");
    if (releaseNoteRepository.existsByReleasePlanId(releasePlanId)) {
      throw alreadyExists(releasePlanId, null);
    }

    ReleaseNote saved =
        saveDetectingConcurrentCreation(
            ReleaseNote.create(
                snowflakeIdGenerator.nextIdValue(),
                releasePlanId,
                command.changes(),
                command.knownIssues(),
                command.upgradeInstructions(),
                actorEmployeeId,
                LocalDateTime.now(clock)));

    eventPublisher.publishEvent(
        new ReleaseNoteCreated(
            saved.getId(),
            releasePlanId,
            plan.getProductId(),
            plan.getName(),
            plan.getTargetVersion(),
            saved.getChanges(),
            saved.getKnownIssues(),
            saved.getUpgradeInstructions(),
            saved.getCreatedBy(),
            saved.getCreatedAt()));
    return saved.getId();
  }

  /**
   * リリースノートを保存し、その場で DB に反映する。同じ計画への同時の作成は一意制約（uk_release_notes_release_plan）の違反として
   * flush のときに検出し、単一性の違反（409）に変換する。DB のメッセージは応答に含めない。
   */
  private ReleaseNote saveDetectingConcurrentCreation(ReleaseNote note) {
    try {
      return releaseNoteRepository.saveAndFlush(note);
    } catch (DataIntegrityViolationException e) {
      throw alreadyExists(note.getReleasePlanId(), e);
    }
  }

  private static IllegalStateException alreadyExists(
      SnowflakeId releasePlanId, @Nullable Throwable cause) {
    return new IllegalStateException(
        "Release note already exists: release plan " + releasePlanId.value(), cause);
  }
}
