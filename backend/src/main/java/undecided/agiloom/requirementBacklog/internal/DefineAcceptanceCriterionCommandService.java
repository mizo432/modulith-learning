package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.AcceptanceCriteriaDefined;
import undecided.agiloom.requirementBacklog.spi.AcceptanceCriterion;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 受入条件定義サービス（UC-BL-015）。
 *
 * <p>バックログ項目へ受入条件（INF-BL-02）を定義します。条件名と説明は必須で、
 * 各テキストは500文字以内です。定義はスクラムチームのメンバー（PO・SM を含む）のみ可能で、
 * 定義後に EVT-BL-011「受入条件が定義された」を発行します。
 */
@Service
@Transactional
class DefineAcceptanceCriterionCommandService {

  private final AcceptanceCriterionRepository acceptanceCriterionRepository;
  private final BacklogItemRepository backlogItemRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  DefineAcceptanceCriterionCommandService(
      @NonNull AcceptanceCriterionRepository acceptanceCriterionRepository,
      @NonNull BacklogItemRepository backlogItemRepository,
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.acceptanceCriterionRepository = acceptanceCriterionRepository;
    this.backlogItemRepository = backlogItemRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  AcceptanceCriterion execute(@NonNull DefineAcceptanceCriterionCommand command) {
    validateText("conditionName", command.conditionName(), true);
    validateText("description", command.description(), true);
    validateText("scenario", command.scenario(), false);
    validateText("expectedResult", command.expectedResult(), false);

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
          "Only scrum team members can define acceptance criteria");
    }
    LocalDateTime now = LocalDateTime.now(clock);
    AcceptanceCriterion criterion =
        AcceptanceCriterion.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .backlogItemId(command.backlogItemId())
            .conditionName(command.conditionName())
            .description(command.description())
            .scenario(command.scenario())
            .expectedResult(command.expectedResult())
            .createdAt(now)
            .updatedAt(now)
            .build();
    criterion = acceptanceCriterionRepository.save(criterion);
    eventPublisher.publishEvent(
        new AcceptanceCriteriaDefined(
            criterion.getId(),
            criterion.getBacklogItemId(),
            criterion.getConditionName(),
            command.actorEmployeeId(),
            now));
    return criterion;
  }

  private void validateText(String field, @Nullable String value, boolean required) {
    if (value == null || value.isBlank()) {
      if (required) {
        throw new IllegalArgumentException(
            "Acceptance criterion " + field + " must not be empty");
      }
      return;
    }
    if (value.length() > AcceptanceCriterion.TEXT_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Acceptance criterion "
              + field
              + " must not exceed "
              + AcceptanceCriterion.TEXT_MAX_LENGTH
              + " characters");
    }
  }
}
