package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.UndecidedItem;

/**
 * 未決定事項状態更新サービス（UC-BL-034）。
 *
 * <p>未決定事項を「決定済み」（決定内容を記録）または「却下」（却下理由を記録）に変更します。
 * 遷移は「未決定」からのみ許可されます（COND-BL-10）。更新はスクラムチームメンバーのみ可能です。
 */
@Service
@Transactional
class UpdateUndecidedItemStatusCommandService {

  private final UndecidedItemRepository undecidedItemRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final Clock clock;

  UpdateUndecidedItemStatusCommandService(
      @NonNull UndecidedItemRepository undecidedItemRepository,
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      @NonNull Clock clock) {
    this.undecidedItemRepository = undecidedItemRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.clock = clock;
  }

  /**
   * 未決定事項の状態を更新します。
   *
   * @param command 更新コマンド
   */
  public void execute(@NonNull UpdateUndecidedItemStatusCommand command) {
    UndecidedItem item =
        undecidedItemRepository
            .findById(command.undecidedItemId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Undecided item not found: " + command.undecidedItemId()));

    ScrumTeamSubset team =
        scrumTeamSubsetRepository
            .findById(item.getScrumTeamId())
            .orElseThrow(
                () -> new IllegalArgumentException("Scrum team not found: " + item.getScrumTeamId()));

    if (!team.isTeamMember(command.actorEmployeeId())) {
      throw new BacklogItemPermissionDeniedException("Not a team member");
    }

    LocalDateTime now = LocalDateTime.now(clock);
    switch (command.targetStatus()) {
      case DECIDED -> {
        if (command.decisionContent() == null || command.decisionContent().isBlank()) {
          throw new IllegalArgumentException("Decision content is required");
        }
        item.decide(command.decisionContent(), now);
      }
      case REJECTED -> {
        if (command.rejectionReason() == null || command.rejectionReason().isBlank()) {
          throw new IllegalArgumentException("Rejection reason is required");
        }
        item.reject(command.rejectionReason(), now);
      }
      case UNDECIDED ->
          throw new IllegalArgumentException("Target status must be DECIDED or REJECTED");
    }
    undecidedItemRepository.save(item);
  }
}
