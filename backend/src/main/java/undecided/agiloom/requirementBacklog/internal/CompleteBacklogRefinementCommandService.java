package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogRefinementCompleted;

/**
 * リファインメント完了サービス（UC-BL-018）。
 *
 * <p>バックログ項目のリファインメント完了を記録します。
 * 説明・分割・受入条件・依存関係の確認と修正は各機能で行い、
 * 本サービスはその完了を項目のリファインメント完了日時（準備状況）として記録し、
 * EVT-BL-020「バックログリファインメントが完了した」を発行します。
 * 完了はスクラムチームのメンバー（PO・SM を含む）のみ可能で、
 * 既に完了している項目に対しても再度完了できます（完了日時が更新されます）。
 */
@Service
@Transactional
class CompleteBacklogRefinementCommandService {

  private final BacklogItemRepository backlogItemRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  CompleteBacklogRefinementCommandService(
      @NonNull BacklogItemRepository backlogItemRepository,
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.backlogItemRepository = backlogItemRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  BacklogItem execute(@NonNull CompleteBacklogRefinementCommand command) {
    BacklogItem item =
        backlogItemRepository
            .findById(command.backlogItemId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "BacklogItem not found: " + command.backlogItemId()));
    ScrumTeamSubset team =
        scrumTeamSubsetRepository
            .findById(item.getScrumTeamId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Scrum team not found: " + item.getScrumTeamId()));
    if (!team.isTeamMember(command.actorEmployeeId())) {
      throw new BacklogItemPermissionDeniedException(
          "Only scrum team members can complete a refinement");
    }
    LocalDateTime now = LocalDateTime.now(clock);
    item.completeRefinement(now);
    backlogItemRepository.save(item);
    eventPublisher.publishEvent(
        new BacklogRefinementCompleted(item.getId(), command.actorEmployeeId(), now));
    return item;
  }
}
