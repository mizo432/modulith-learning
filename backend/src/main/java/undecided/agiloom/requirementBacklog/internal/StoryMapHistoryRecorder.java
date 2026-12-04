package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeHistory;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeTarget;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeType;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/**
 * Story Map変更履歴の記録コンポーネント（INF-BL-21、UC-BL-023 第3段）。
 *
 * <p>各コマンドサービスが変更の直後に呼びます。変更内容は人が読める要約文とし、
 * 最大長を超える場合は切り詰めます。
 */
@Component
class StoryMapHistoryRecorder {

  private final StoryMapChangeHistoryRepository changeHistoryRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final Clock clock;

  StoryMapHistoryRecorder(
      @NonNull StoryMapChangeHistoryRepository changeHistoryRepository,
      @NonNull SnowflakeIdGenerator snowflakeIdGenerator,
      @NonNull Clock clock) {
    this.changeHistoryRepository = changeHistoryRepository;
    this.snowflakeIdGenerator = snowflakeIdGenerator;
    this.clock = clock;
  }

  /** 変更を1件記録します。 */
  public void record(
      @NonNull SnowflakeId storyMapId,
      @NonNull StoryMapChangeType changeType,
      @NonNull StoryMapChangeTarget target,
      @Nullable SnowflakeId targetId,
      @Nullable String changeContent,
      @NonNull SnowflakeId changedById) {
    String content = changeContent;
    if (content != null && content.length() > StoryMapChangeHistory.CONTENT_MAX_LENGTH) {
      content = content.substring(0, StoryMapChangeHistory.CONTENT_MAX_LENGTH);
    }
    changeHistoryRepository.save(
        StoryMapChangeHistory.builder()
            .id(snowflakeIdGenerator.nextIdValue())
            .storyMapId(storyMapId)
            .changeType(changeType)
            .targetEntity(target.name())
            .targetId(targetId)
            .changeContent(content)
            .changedById(changedById)
            .changedAt(LocalDateTime.now(clock))
            .build());
  }

  /** マップの変更履歴をすべて削除します（マップ削除時のカスケード）。 */
  public void deleteAllOfMap(@NonNull SnowflakeId storyMapId) {
    changeHistoryRepository.deleteByStoryMapId(storyMapId);
  }
}
