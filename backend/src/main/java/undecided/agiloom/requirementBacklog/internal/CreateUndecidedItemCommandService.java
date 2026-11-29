package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.UndecidedItem;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * 未決定事項登録サービス（UC-BL-033）。
 *
 * <p>タイトルとカテゴリは必須です（BR-BL-06）。登録はスクラムチームメンバーのみ可能です。
 * 登録された未決定事項は「未決定」状態になります。
 */
@Service
@Transactional
class CreateUndecidedItemCommandService {

  private final UndecidedItemRepository undecidedItemRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final Clock clock;

  CreateUndecidedItemCommandService(
      @NonNull UndecidedItemRepository undecidedItemRepository,
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull Clock clock) {
    this.undecidedItemRepository = undecidedItemRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.clock = clock;
  }

  /**
   * 未決定事項を登録します。
   *
   * @param command 登録コマンド
   * @return 登録された未決定事項のID
   */
  public SnowflakeId execute(@NonNull CreateUndecidedItemCommand command) {
    if (command.title().isBlank()) {
      throw new IllegalArgumentException("Undecided item title must not be empty");
    }
    if (command.title().length() > UndecidedItem.TITLE_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Undecided item title must not exceed " + UndecidedItem.TITLE_MAX_LENGTH + " characters");
    }
    if (command.category() == null) {
      throw new IllegalArgumentException("Undecided item category is required");
    }

    ScrumTeamSubset team =
        scrumTeamSubsetRepository
            .findById(command.scrumTeamId())
            .orElseThrow(
                () -> new IllegalArgumentException("Scrum team not found: " + command.scrumTeamId()));

    if (!team.isTeamMember(command.actorEmployeeId())) {
      throw new BacklogItemPermissionDeniedException("Not a team member");
    }

    LocalDateTime now = LocalDateTime.now(clock);
    UndecidedItem item =
        UndecidedItem.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .scrumTeamId(command.scrumTeamId())
            .title(command.title())
            .category(command.category())
            .details(command.details())
            .creatorEmployeeId(command.actorEmployeeId())
            .createdAt(now)
            .updatedAt(now)
            .build();
    item = undecidedItemRepository.save(item);
    return item.getId();
  }
}
