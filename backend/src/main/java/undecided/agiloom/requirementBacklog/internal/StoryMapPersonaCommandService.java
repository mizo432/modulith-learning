package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapPersona;
import undecided.agiloom.requirementBacklog.spi.StoryMapUpdated;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeTarget;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeType;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Story Map Personaコマンドサービス（UC-BL-023、INF-BL-19）。
 *
 * <p>Story MapへのPersonaの設定と解除を扱います。1つのマップに複数のPersonaを
 * 設定できます（BR-USM-02）。Personaの存在検証はしません（第1段のproductIdや
 * ActivityのpersonaIdと同じ扱いで、画面ではPersonaマスタの一覧から選択します）。
 * 編集はチームメンバーのみ可能です。変更のたびにStoryMapUpdated（EVT-BL-022）を発行します。
 */
@Service
@Transactional
class StoryMapPersonaCommandService {

  private final StoryMapPersonaRepository storyMapPersonaRepository;
  private final StoryMapSupport support;
  private final StoryMapHistoryRecorder historyRecorder;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final ApplicationEventPublisher eventPublisher;
  private final Clock clock;

  StoryMapPersonaCommandService(
      @NonNull StoryMapPersonaRepository storyMapPersonaRepository,
      @NonNull StoryMapSupport support,
      @NonNull StoryMapHistoryRecorder historyRecorder,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull ApplicationEventPublisher eventPublisher,
      @NonNull Clock clock) {
    this.storyMapPersonaRepository = storyMapPersonaRepository;
    this.support = support;
    this.historyRecorder = historyRecorder;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.eventPublisher = eventPublisher;
    this.clock = clock;
  }

  /** Story MapにPersonaを設定します。設定済みの場合は競合エラーです。 */
  public void execute(@NonNull SetStoryMapPersonaCommand command) {
    StoryMap storyMap = support.requireMap(command.storyMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    if (storyMapPersonaRepository
        .findByStoryMapIdAndPersonaId(command.storyMapId(), command.personaId())
        .isPresent()) {
      throw new IllegalStateException("Persona is already set on the story map");
    }
    LocalDateTime now = LocalDateTime.now(clock);
    storyMapPersonaRepository.save(
        StoryMapPersona.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .storyMapId(command.storyMapId())
            .personaId(command.personaId())
            .createdAt(now)
            .build());
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.CREATE,
        StoryMapChangeTarget.PERSONA,
        command.personaId(),
        "Personaを設定",
        command.actorEmployeeId());
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  /** Story MapからPersonaを解除します。未設定の場合はエラーです。 */
  public void execute(@NonNull RemoveStoryMapPersonaCommand command) {
    StoryMap storyMap = support.requireMap(command.storyMapId());
    support.requireEditor(storyMap, command.actorEmployeeId());
    StoryMapPersona link =
        storyMapPersonaRepository
            .findByStoryMapIdAndPersonaId(command.storyMapId(), command.personaId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Persona is not set on the story map: " + command.personaId()));
    storyMapPersonaRepository.delete(link);
    historyRecorder.record(
        storyMap.getId(),
        StoryMapChangeType.DELETE,
        StoryMapChangeTarget.PERSONA,
        command.personaId(),
        "Personaを解除",
        command.actorEmployeeId());
    LocalDateTime now = LocalDateTime.now(clock);
    support.touchMap(storyMap, command.actorEmployeeId(), now);
    publishUpdated(storyMap, command.actorEmployeeId(), now);
  }

  private void publishUpdated(StoryMap storyMap, SnowflakeId actorEmployeeId, LocalDateTime now) {
    eventPublisher.publishEvent(
        new StoryMapUpdated(storyMap.getId(), storyMap.getScrumTeamId(), actorEmployeeId, now));
  }
}
