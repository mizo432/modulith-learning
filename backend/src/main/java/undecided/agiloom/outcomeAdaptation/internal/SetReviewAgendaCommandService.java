package undecided.agiloom.outcomeAdaptation.internal;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgenda;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgendaSet;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprint;
import undecided.agiloom.outcomeAdaptation.spi.ReviewTargetSprintQuery;
import undecided.agiloom.outcomeAdaptation.spi.ScrumTeamRoleCheck;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Review議題設定コマンドサービス（UC-SR-004）。
 *
 * <p>開始済みの Sprint Review に Review議題（INF-SR-03）を順序付きで設定し、議題 1 件ごとに EVT-SR-004（{@link
 * ReviewAgendaSet}）を発行する。設定できるのは対象 Sprint のチームの PO または SM のみ（関連アクター ACT-02・ACT-03）。
 *
 * <p>判定順は、Sprint Review の存在（404）→ Sprint の存在（404）→ 権限（403）→ 状態（409）→ 議題の照合（400）。
 * 権限のない操作者に Review の状態を明かさず、状態が不整合なら議題の照合はしない。
 */
@Service
@Transactional
class SetReviewAgendaCommandService {

  private final SprintReviewRepository sprintReviewRepository;
  private final ReviewTargetSprintQuery reviewTargetSprintQuery;
  private final ScrumTeamRoleCheck scrumTeamRoleCheck;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  SetReviewAgendaCommandService(
      SprintReviewRepository sprintReviewRepository,
      ReviewTargetSprintQuery reviewTargetSprintQuery,
      ScrumTeamRoleCheck scrumTeamRoleCheck,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintReviewRepository = sprintReviewRepository;
    this.reviewTargetSprintQuery = reviewTargetSprintQuery;
    this.scrumTeamRoleCheck = scrumTeamRoleCheck;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * Review議題を設定する。
   *
   * @param command 設定する議題
   * @return 議題を設定した Sprint Review の ID
   * @throws EntityNotFoundException Sprint Review が開始されていない、または対象 Sprint が存在しない場合
   * @throws SprintReviewPermissionDeniedException 操作者が対象チームの PO または SM でない場合
   * @throws IllegalStateException Sprint Review が準備中・準備完了でない場合
   * @throws IllegalArgumentException 議題名が重複する、または必須議題がない場合
   */
  public SnowflakeId execute(SetReviewAgendaCommand command) {
    SnowflakeId sprintId = command.sprintId();
    SnowflakeId actorEmployeeId = command.actorEmployeeId();

    SprintReview review =
        SprintReviewCommandSupport.requireSprintReview(sprintReviewRepository, sprintId);
    ReviewTargetSprint target =
        SprintReviewCommandSupport.requireTargetSprint(reviewTargetSprintQuery, sprintId);
    SprintReviewCommandSupport.requireProductOwnerOrScrumMaster(
        scrumTeamRoleCheck, target.scrumTeamId(), actorEmployeeId, "set a Review agenda");
    review.requireAgendaSettable();

    LocalDateTime now = LocalDateTime.now(clock);
    List<SetReviewAgendaCommand.AgendaItem> items = command.agendaItems();
    // 順序はリクエストの並び順（1 から）とする（UC-SR-004 基本フロー3・代替フロー3a）
    review.setAgenda(
        IntStream.range(0, items.size())
            .mapToObj(
                index ->
                    ReviewAgenda.create(
                        snowflakeIdGenerator.nextIdValue(),
                        items.get(index).agendaType(),
                        items.get(index).title(),
                        index + 1,
                        items.get(index).description(),
                        now))
            .toList(),
        now);
    SprintReview saved = sprintReviewRepository.save(review);

    for (ReviewAgenda agenda : saved.getAgendaItems()) {
      eventPublisher.publishEvent(
          new ReviewAgendaSet(
              agenda.getId(),
              saved.getId(),
              saved.getSprintId(),
              agenda.getTitle(),
              agenda.getDescription(),
              agenda.getAgendaType(),
              agenda.getDisplayOrder(),
              actorEmployeeId,
              now));
    }
    return saved.getId();
  }
}
