package undecided.agiloom.requirementBacklog.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeHistory;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeTarget;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeType;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;

/** StoryMapHistoryRecorder の単体テスト（UC-BL-023 第3段、INF-BL-21）。 */
@ExtendWith(MockitoExtension.class)
class StoryMapHistoryRecorderTest {

  private static final SnowflakeId MAP_ID = SnowflakeId.of(112_900_101L);
  private static final SnowflakeId TARGET_ID = SnowflakeId.of(112_900_102L);
  private static final SnowflakeId ACTOR_ID = SnowflakeId.of(112_900_103L);
  private static final SnowflakeId HISTORY_ID = SnowflakeId.of(112_900_104L);

  @Mock private StoryMapChangeHistoryRepository changeHistoryRepository;
  @Mock private SnowflakeIdGenerator snowflakeIdGenerator;

  private StoryMapHistoryRecorder recorder;

  @BeforeEach
  void setUp() {
    Clock clock = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneId.of("Asia/Tokyo"));
    recorder = new StoryMapHistoryRecorder(changeHistoryRepository, snowflakeIdGenerator, clock);
    lenient().when(snowflakeIdGenerator.nextIdValue()).thenReturn(HISTORY_ID);
  }

  @Test
  void 変更を記録できる() {
    recorder.record(
        MAP_ID,
        StoryMapChangeType.CREATE,
        StoryMapChangeTarget.ACTIVITY,
        TARGET_ID,
        "Activity「探す」を作成",
        ACTOR_ID);

    ArgumentCaptor<StoryMapChangeHistory> captor =
        ArgumentCaptor.forClass(StoryMapChangeHistory.class);
    verify(changeHistoryRepository).save(captor.capture());
    StoryMapChangeHistory saved = captor.getValue();
    assertThat(saved.getId()).isEqualTo(HISTORY_ID);
    assertThat(saved.getStoryMapId()).isEqualTo(MAP_ID);
    assertThat(saved.getChangeType()).isEqualTo(StoryMapChangeType.CREATE);
    assertThat(saved.getTargetEntity()).isEqualTo("ACTIVITY");
    assertThat(saved.getTargetId()).isEqualTo(TARGET_ID);
    assertThat(saved.getChangeContent()).isEqualTo("Activity「探す」を作成");
    assertThat(saved.getChangedById()).isEqualTo(ACTOR_ID);
    assertThat(saved.getChangedAt()).isEqualTo("2026-12-04T19:00:00");
  }

  @Test
  void 変更内容が最大長を超える場合は切り詰める() {
    recorder.record(
        MAP_ID,
        StoryMapChangeType.UPDATE,
        StoryMapChangeTarget.STORY_MAP,
        MAP_ID,
        "あ".repeat(2001),
        ACTOR_ID);

    ArgumentCaptor<StoryMapChangeHistory> captor =
        ArgumentCaptor.forClass(StoryMapChangeHistory.class);
    verify(changeHistoryRepository).save(captor.capture());
    assertThat(captor.getValue().getChangeContent()).hasSize(2000);
  }

  @Test
  void マップの履歴をすべて削除できる() {
    recorder.deleteAllOfMap(MAP_ID);

    verify(changeHistoryRepository).deleteByStoryMapId(MAP_ID);
  }
}
