package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BusinessRuleRegistered;

/**
 * 業務ルール登録サービス（UC-BL-014）。
 *
 * <p>バックログ項目へ業務ルール（内容・例外・受入条件）を登録します。
 * 業務ルールは INF-BL-01（バックログ項目）の一部として項目に保持し、
 * 再登録した場合は新しい内容で上書きします。
 * 登録はスクラムチームのメンバー（PO・SM を含む）のみ可能で、
 * 登録後に EVT-BL-017「業務ルールが登録された」を発行します。
 * 内容の必須・最大長の検証は {@link BacklogItem#registerBusinessRule} で行います。
 */
@Service
@Transactional
class RegisterBusinessRuleCommandService {

  private final BacklogItemRepository backlogItemRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  RegisterBusinessRuleCommandService(
      @NonNull BacklogItemRepository backlogItemRepository,
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.backlogItemRepository = backlogItemRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  BacklogItem execute(@NonNull RegisterBusinessRuleCommand command) {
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
          "Only scrum team members can register a business rule");
    }
    LocalDateTime now = LocalDateTime.now(clock);
    item.registerBusinessRule(
        command.content(), command.exception(), command.acceptanceCriteria(), now);
    backlogItemRepository.save(item);
    eventPublisher.publishEvent(
        new BusinessRuleRegistered(
            item.getId(), command.content(), command.actorEmployeeId(), now));
    return item;
  }
}
