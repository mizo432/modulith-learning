package undecided.agiloom.sprintExecution.internal.command;

import jakarta.persistence.EntityNotFoundException;
import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidate;
import undecided.agiloom.requirementBacklog.spi.SourceControlCandidateQuery;
import undecided.agiloom.requirementBacklog.spi.SourceControlExternalException;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.agiloom.sprintExecution.internal.ActivityRepository;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemRepository;
import undecided.agiloom.sprintExecution.internal.SprintBacklogItemSourceControlLinkRepository;
import undecided.agiloom.sprintExecution.internal.SprintRepository;
import undecided.agiloom.sprintExecution.spi.Activity;
import undecided.agiloom.sprintExecution.spi.ActivityRecorded;
import undecided.agiloom.sprintExecution.spi.ActivityType;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItem;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItemSourceControlLink;
import undecided.agiloom.sprintExecution.spi.SprintBacklogItemSourceControlLinked;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * ソース管理情報関連付けコマンドサービス（UC-SP-018）。
 *
 * <p>選択したコミット・ブランチ・PR を ES-03（ソース管理システム）から取得し、Sprint Backlog項目（INF-SP-03）に
 * 関連付けてアクティビティ（INF-SP-07、SOURCE_CONTROL_LINKED）を記録する。保存後に EVT-SP-014
 * （{@link SprintBacklogItemSourceControlLinked}）、記録後に EVT-SP-016（{@link ActivityRecorded}）を発行する。
 *
 * <p>入力・存在・重複の検査は ES-03 への問い合わせより前に行い、ES-03 で失敗した場合は何も保存しない。
 */
@Service
@Transactional
public class LinkSprintSourceControlInfoCommandService {

  private final SprintRepository sprintRepository;
  private final SprintBacklogItemRepository sprintBacklogItemRepository;
  private final SprintBacklogItemSourceControlLinkRepository linkRepository;
  private final ActivityRepository activityRepository;
  private final SourceControlCandidateQuery sourceControlCandidateQuery;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  public LinkSprintSourceControlInfoCommandService(
      SprintRepository sprintRepository,
      SprintBacklogItemRepository sprintBacklogItemRepository,
      SprintBacklogItemSourceControlLinkRepository linkRepository,
      ActivityRepository activityRepository,
      SourceControlCandidateQuery sourceControlCandidateQuery,
      SnowflakeIdGenerator snowflakeIdGenerator,
      ApplicationEventPublisher eventPublisher,
      Clock clock) {
    this.sprintRepository = sprintRepository;
    this.sprintBacklogItemRepository = sprintBacklogItemRepository;
    this.linkRepository = linkRepository;
    this.activityRepository = activityRepository;
    this.sourceControlCandidateQuery = sourceControlCandidateQuery;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /**
   * ソース管理情報を関連付ける。
   *
   * @param command 関連付け内容
   * @return 関連付けのID
   * @throws IllegalArgumentException 入力が不足・不正な場合、または指定した識別子が ES-03 の候補に無い場合
   * @throws EntityNotFoundException 対象スプリント・Sprint Backlog項目が存在しない（論理削除済み・別スプリント所属を含む）場合
   * @throws IllegalStateException 同じ項目・種別・識別子の関連付けが既にある場合、または ES-03 と未連携の場合
   * @throws SourceControlExternalException ES-03 への接続や応答に失敗した場合
   */
  public SnowflakeId execute(@NonNull LinkSprintSourceControlInfoCommand command) {
    SnowflakeId sprintId = require(command.getSprintId(), "sprintId");
    SnowflakeId itemId = require(command.getSprintBacklogItemId(), "sprintBacklogItemId");
    SourceControlLinkType linkType = require(command.getLinkType(), "linkType");
    String identifier = checkIdentifier(command.getIdentifier());
    SnowflakeId actorId = require(command.getActorEmployeeId(), "actorEmployeeId");

    sprintRepository
        .findById(sprintId)
        .filter(sprint -> sprint.getDeletedAt() == null)
        .orElseThrow(() -> new EntityNotFoundException("Sprint not found: " + sprintId.value()));
    SprintBacklogItem item =
        sprintBacklogItemRepository
            .findById(itemId)
            .filter(found -> found.getDeletedAt() == null)
            .filter(found -> sprintId.equals(found.getSprintId()))
            .orElseThrow(
                () ->
                    new EntityNotFoundException(
                        "Sprint Backlog item not found: " + itemId.value()));
    if (linkRepository.existsBySprintBacklogItemIdAndLinkTypeAndIdentifier(
        itemId, linkType, identifier)) {
      throw new IllegalStateException(
          "Source control info already linked: " + linkType + " " + identifier);
    }

    SourceControlCandidate candidate =
        sourceControlCandidateQuery.fetchCandidates(item.getBacklogItemId(), linkType).stream()
            .filter(found -> identifier.equals(found.identifier()))
            .findFirst()
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Source control info not found in ES-03: " + linkType + " " + identifier));

    LocalDateTime now = LocalDateTime.now(clock);
    SprintBacklogItemSourceControlLink saved =
        linkRepository.save(
            SprintBacklogItemSourceControlLink.create(
                snowflakeIdGenerator.nextIdValue(),
                itemId,
                linkType,
                candidate.identifier(),
                candidate.title(),
                candidate.url(),
                actorId,
                now,
                now));

    Activity activity =
        activityRepository.save(
            Activity.create(
                snowflakeIdGenerator.nextIdValue(),
                sprintId,
                actorId,
                ActivityType.SOURCE_CONTROL_LINKED,
                "ソース管理情報を関連付け: " + linkType + " " + identifier,
                itemId,
                now));

    eventPublisher.publishEvent(
        new SprintBacklogItemSourceControlLinked(
            saved.getId(),
            sprintId,
            saved.getSprintBacklogItemId(),
            saved.getLinkType(),
            saved.getIdentifier(),
            saved.getTitle(),
            saved.getUrl(),
            saved.getLinkedBy(),
            now));
    eventPublisher.publishEvent(
        new ActivityRecorded(
            activity.getId(),
            activity.getSprintId(),
            activity.getActorId(),
            activity.getActivityType(),
            activity.getDescription(),
            activity.getTargetItemId(),
            now));
    return saved.getId();
  }

  /** 識別子は必須（空白のみ不可）・最大 {@link SprintBacklogItemSourceControlLink#IDENTIFIER_MAX_LENGTH} 文字。 */
  private static String checkIdentifier(@Nullable String identifier) {
    if (identifier == null || identifier.isBlank()) {
      throw new IllegalArgumentException("Source control link identifier must not be blank");
    }
    if (identifier.length() > SprintBacklogItemSourceControlLink.IDENTIFIER_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Source control link identifier must be at most "
              + SprintBacklogItemSourceControlLink.IDENTIFIER_MAX_LENGTH
              + " characters");
    }
    return identifier;
  }

  private static <T> T require(@Nullable T value, String name) {
    if (value == null) {
      throw new IllegalArgumentException("Source control link " + name + " must not be null");
    }
    return value;
  }
}
