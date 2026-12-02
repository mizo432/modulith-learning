package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapActivity;
import undecided.agiloom.requirementBacklog.spi.StoryMapPersona;
import undecided.agiloom.requirementBacklog.spi.StoryMapStory;
import undecided.agiloom.requirementBacklog.spi.StoryMapTask;

/**
 * Story Mapのツリー構造データ（UC-BL-023 第1段）。
 *
 * <p>Activity→Task→配置Storyの階層と、配置先バックログ項目を解決済みで保持します。
 */
record StoryMapTreeData(StoryMap storyMap, List<StoryMapPersona> personas, List<ActivityNode> activities) {

  record ActivityNode(StoryMapActivity activity, List<TaskNode> tasks) {}

  record TaskNode(StoryMapTask task, List<StoryNode> stories) {}

  record StoryNode(StoryMapStory placement, BacklogItem backlogItem) {}
}
