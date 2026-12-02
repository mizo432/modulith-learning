package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemSourceControlLink;
import undecided.agiloom.requirementBacklog.spi.SourceControlInfoLinked;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * バックログ項目にソース管理情報を関連付けるコマンドサービス（UC-BL-025）。
 *
 * <p>関連付けは手動登録方式とし、種別・識別子・URL・タイトルを入力して関連付けます（Issue #828、案A）。
 * ES-03からの自動取得は #1131 で扱います。権限はスクラムチームのメンバー全員（UC のアクターは開発チーム）。
 */
@Service
@Transactional
class LinkSourceControlInfoCommandService {

  private final BacklogItemRepository backlogItemRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final BacklogItemSourceControlLinkRepository linkRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  LinkSourceControlInfoCommandService(
      BacklogItemRepository backlogItemRepository,
      ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      BacklogItemSourceControlLinkRepository linkRepository,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.backlogItemRepository = backlogItemRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.linkRepository = linkRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  SnowflakeId execute(@NonNull LinkSourceControlInfoCommand command) {
    BacklogItem backlogItem =
        backlogItemRepository
            .findById(command.getBacklogItemId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "BacklogItem not found: " + command.getBacklogItemId()));
    ScrumTeamSubset scrumTeam =
        scrumTeamSubsetRepository
            .findById(backlogItem.getScrumTeamId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "ScrumTeam not found: " + backlogItem.getScrumTeamId()));
    if (!scrumTeam.isTeamMember(command.getActorEmployeeId())) {
      throw new BacklogItemPermissionDeniedException(
          "Only team members can manage source control links");
    }
    String identifier = command.getIdentifier();
    if (identifier == null || identifier.isBlank()) {
      throw new IllegalArgumentException("Identifier must not be blank");
    }
    if (identifier.length() > BacklogItemSourceControlLink.IDENTIFIER_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Identifier must be at most "
              + BacklogItemSourceControlLink.IDENTIFIER_MAX_LENGTH
              + " characters");
    }
    if (command.getUrl() != null
        && command.getUrl().length() > BacklogItemSourceControlLink.URL_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "URL must be at most " + BacklogItemSourceControlLink.URL_MAX_LENGTH + " characters");
    }
    if (command.getTitle() != null
        && command.getTitle().length() > BacklogItemSourceControlLink.TITLE_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Title must be at most " + BacklogItemSourceControlLink.TITLE_MAX_LENGTH + " characters");
    }
    if (linkRepository
        .findByBacklogItemIdAndLinkTypeAndIdentifier(
            command.getBacklogItemId(), command.getLinkType(), identifier)
        .isPresent()) {
      throw new IllegalStateException("The source control link already exists");
    }
    LocalDateTime now = LocalDateTime.now(clock);
    BacklogItemSourceControlLink link =
        BacklogItemSourceControlLink.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .backlogItemId(command.getBacklogItemId())
            .linkType(command.getLinkType())
            .identifier(identifier)
            .url(command.getUrl())
            .title(command.getTitle())
            .linkedBy(command.getActorEmployeeId())
            .createdAt(now)
            .updatedAt(now)
            .build();
    linkRepository.save(link);
    eventPublisher.publishEvent(
        new SourceControlInfoLinked(
            link.getId(),
            command.getBacklogItemId(),
            command.getLinkType(),
            identifier,
            backlogItem.getScrumTeamId(),
            command.getActorEmployeeId(),
            now));
    return link.getId();
  }
}
