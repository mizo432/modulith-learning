package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipant;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRegistered;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRole;
import undecided.agiloom.outcomeAdaptation.spi.ReviewScrumTeam;
import undecided.agiloom.outcomeAdaptation.spi.ReviewScrumTeamQuery;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Review 参加者登録コマンドサービス（UC-SR-003）。
 *
 * <p>開始済みの Sprint Review に Review 参加者（INF-SR-02）を追加で登録し、参加者ごとに EVT-SR-003（{@link
 * ReviewParticipantRegistered}）を発行する。登録できるのは対象 Sprint のチームの PO・SM のみ。
 *
 * <p>判定順は、Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ 状態（409）→ チーム構成の取得
 * （404）→ 照合（400）。照合では、従業員の重複、役割とチーム内の立場の一致（制約2）、登録済みと今回分を合わせて
 * Scrum Team 全員が含まれること（制約1）を確かめる。
 */
@Service
@Transactional
class RegisterReviewParticipantsCommandService {

  private final SprintReviewRepository sprintReviewRepository;
  private final ReviewTargetSprintQuery reviewTargetSprintQuery;
  private final ScrumTeamRoleCheck scrumTeamRoleCheck;
  private final ReviewScrumTeamQuery reviewScrumTeamQuery;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  RegisterReviewParticipantsCommandService(
      SprintReviewRepository sprintReviewRepository,
      ReviewTargetSprintQuery reviewTargetSprintQuery,
      ScrumTeamRoleCheck scrumTeamRoleCheck,
      ReviewScrumTeamQuery reviewScrumTeamQuery,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintReviewRepository = sprintReviewRepository;
    this.reviewTargetSprintQuery = reviewTargetSprintQuery;
    this.scrumTeamRoleCheck = scrumTeamRoleCheck;
    this.reviewScrumTeamQuery = reviewScrumTeamQuery;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * Review 参加者を登録する。
   *
   * @param command 登録内容
   * @return 参加者を登録した Sprint Review の ID
   * @throws EntityNotFoundException Sprint Review が開始されていない、対象 Sprint が存在しない、またはチームが存在しない場合
   * @throws SprintReviewPermissionDeniedException 操作者が対象チームの PO または SM でない場合
   * @throws IllegalStateException Sprint Review が準備中・準備完了でない場合
   * @throws IllegalArgumentException 参加者がチーム構成と一致しない（制約1・2）、または参加者名・従業員が重複する場合
   */
  public SnowflakeId execute(RegisterReviewParticipantsCommand command) {
    SnowflakeId sprintId = command.sprintId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    SprintReview review =
        SprintReviewCommandSupport.requireSprintReview(sprintReviewRepository, sprintId);
    ReviewTargetSprint target =
        SprintReviewCommandSupport.requireTargetSprint(reviewTargetSprintQuery, sprintId);
    SprintReviewCommandSupport.requireProductOwnerOrScrumMaster(
        scrumTeamRoleCheck,
        target.scrumTeamId(),
        actorEmployeeId,
        "register Sprint Review participants");
    review.requireParticipantsRegistrable();
    ReviewScrumTeam team =
        reviewScrumTeamQuery
            .findById(target.scrumTeamId())
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Scrum Team not found: " + target.scrumTeamId().value()));
    reconcile(command.participants(), review.getParticipants(), team);

    LocalDateTime now = LocalDateTime.now(clock);
    List<ReviewParticipant> newParticipants =
        command.participants().stream()
            .map(
                participant ->
                    ReviewParticipant.create(
                        snowflakeIdGenerator.nextIdValue(),
                        participant.employeeId(),
                        participant.name(),
                        participant.role(),
                        now))
            .toList();
    review.registerParticipants(newParticipants, now);
    SprintReview saved = sprintReviewRepository.save(review);

    for (ReviewParticipant participant : newParticipants) {
      eventPublisher.publishEvent(
          new ReviewParticipantRegistered(
              participant.id(),
              saved.getId(),
              saved.getSprintId(),
              participant.name(),
              participant.role(),
              actorEmployeeId,
              now));
    }
    return saved.getId();
  }

  /** 参加者をチーム構成と照合する（従業員の重複、制約2、制約1）。 */
  private static void reconcile(
      List<RegisterReviewParticipantsCommand.Participant> participants,
      List<ReviewParticipant> registered,
      ReviewScrumTeam team) {
    Set<SnowflakeId> employeeIds = new HashSet<>();
    for (ReviewParticipant participant : registered) {
      SnowflakeId employeeId = participant.employeeId();
      if (employeeId != null) {
        employeeIds.add(employeeId);
      }
    }
    for (RegisterReviewParticipantsCommand.Participant participant : participants) {
      SnowflakeId employeeId = participant.employeeId();
      if (employeeId != null && !employeeIds.add(employeeId)) {
        throw new IllegalArgumentException(
            "Employee is already a participant of the Sprint Review: " + employeeId.value());
      }
      requireRoleMatchesTeam(participant, team);
    }

    Set<SnowflakeId> required = new LinkedHashSet<>();
    SnowflakeId poEmployeeId = team.poEmployeeId();
    if (poEmployeeId != null) {
      required.add(poEmployeeId);
    }
    SnowflakeId smEmployeeId = team.smEmployeeId();
    if (smEmployeeId != null) {
      required.add(smEmployeeId);
    }
    required.addAll(team.memberEmployeeIds());
    required.removeAll(employeeIds);
    if (!required.isEmpty()) {
      throw new IllegalArgumentException(
          "Every Scrum Team member must be a participant: missing "
              + required.stream().map(SnowflakeId::value).filter(Objects::nonNull).sorted().toList());
    }
  }

  /** 役割がチーム内の立場と一致することを検証する（制約2）。PO・SM を先に判定する。 */
  private static void requireRoleMatchesTeam(
      RegisterReviewParticipantsCommand.Participant participant, ReviewScrumTeam team) {
    SnowflakeId employeeId = participant.employeeId();
    ReviewParticipantRole role = participant.role();
    boolean valid;
    if (employeeId == null) {
      valid = role == ReviewParticipantRole.STAKEHOLDER;
    } else {
      boolean po = Objects.equals(employeeId, team.poEmployeeId());
      boolean sm = Objects.equals(employeeId, team.smEmployeeId());
      if (po || sm) {
        valid =
            (po && role == ReviewParticipantRole.PRODUCT_OWNER)
                || (sm && role == ReviewParticipantRole.SCRUM_MASTER);
      } else if (team.memberEmployeeIds().contains(employeeId)) {
        valid = role == ReviewParticipantRole.DEVELOPER;
      } else {
        valid = role == ReviewParticipantRole.STAKEHOLDER;
      }
    }
    if (!valid) {
      throw new IllegalArgumentException(
          "Role "
              + role
              + " does not match the participant's position in the Scrum Team: "
              + participant.name());
    }
  }
}
