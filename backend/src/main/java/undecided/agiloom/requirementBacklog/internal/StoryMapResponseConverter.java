package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.stereotype.Component;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeHistory;
import undecided.agiloom.requirementBacklog.spi.StoryMapChangeTarget;
import undecided.agiloom.requirementBacklog.spi.StoryMapActivity;
import undecided.agiloom.requirementBacklog.spi.StoryMapReleaseSlice;
import undecided.agiloom.requirementBacklog.spi.StoryMapTask;

/** Story Mapレスポンス変換（UC-BL-023 第1段）。 */
@Component
class StoryMapResponseConverter {

  StoryMapResponse toStoryMapResponse(StoryMap map) {
    return StoryMapResponse.builder()
        .id(map.getId())
        .scrumTeamId(String.valueOf(map.getScrumTeamId()))
        .productId(String.valueOf(map.getProductId()))
        .seriesId(map.getSeriesId() == null ? null : String.valueOf(map.getSeriesId()))
        .mapName(map.getMapName())
        .description(map.getDescription())
        .status(map.getStatus().name())
        .statusLabel(map.getStatus().label())
        .mapVersion(map.getMapVersion())
        .creatorEmployeeId(String.valueOf(map.getCreatorEmployeeId()))
        .updatedByEmployeeId(String.valueOf(map.getUpdatedByEmployeeId()))
        .createdAt(map.getCreatedAt())
        .updatedAt(map.getUpdatedAt())
        .build();
  }

  StoryMapChangeHistoryResponse toChangeHistoryResponse(StoryMapChangeHistory history) {
    String targetEntityLabel = null;
    if (history.getTargetEntity() != null) {
      targetEntityLabel =
          StoryMapChangeTarget.valueOf(history.getTargetEntity()).label();
    }
    return StoryMapChangeHistoryResponse.builder()
        .id(history.getId())
        .changeType(history.getChangeType().name())
        .changeTypeLabel(history.getChangeType().label())
        .targetEntity(history.getTargetEntity())
        .targetEntityLabel(targetEntityLabel)
        .targetId(history.getTargetId())
        .changeContent(history.getChangeContent())
        .changedById(history.getChangedById())
        .changedAt(history.getChangedAt())
        .build();
  }

  StoryMapActivityResponse toActivityResponse(StoryMapActivity activity) {
    return StoryMapActivityResponse.builder()
        .id(activity.getId())
        .storyMapId(String.valueOf(activity.getStoryMapId()))
        .name(activity.getName())
        .description(activity.getDescription())
        .personaId(activity.getPersonaId() == null ? null : String.valueOf(activity.getPersonaId()))
        .displayOrder(activity.getDisplayOrder())
        .createdAt(activity.getCreatedAt())
        .updatedAt(activity.getUpdatedAt())
        .build();
  }

  StoryMapReleaseSliceResponse toReleaseSliceResponse(StoryMapReleaseSlice slice) {
    return StoryMapReleaseSliceResponse.builder()
        .id(slice.getId())
        .storyMapId(String.valueOf(slice.getStoryMapId()))
        .name(slice.getName())
        .description(slice.getDescription())
        .displayOrder(slice.getDisplayOrder())
        .createdAt(slice.getCreatedAt())
        .updatedAt(slice.getUpdatedAt())
        .build();
  }

  private StoryMapTreeResponse.AssignedStoryNode toAssignedStoryNode(
      StoryMapTreeData.AssignedStoryNode storyNode) {
    return StoryMapTreeResponse.AssignedStoryNode.builder()
        .assignmentId(String.valueOf(storyNode.assignment().getId()))
        .backlogItemId(String.valueOf(storyNode.assignment().getBacklogItemId()))
        .title(storyNode.backlogItem().getTitle())
        .storyPoint(storyNode.backlogItem().getStoryPoint())
        .status(storyNode.backlogItem().getStatus().name())
        .statusLabel(storyNode.backlogItem().getStatus().label())
        .build();
  }

  private StoryMapTreeResponse.ReleaseSliceNode toReleaseSliceNode(
      StoryMapTreeData.SliceNode sliceNode) {
    List<StoryMapTreeResponse.AssignedStoryNode> stories =
        sliceNode.stories().stream().map(this::toAssignedStoryNode).toList();
    int totalStoryPoints =
        sliceNode.stories().stream()
            .mapToInt(
                storyNode ->
                    storyNode.backlogItem().getStoryPoint() == null
                        ? 0
                        : storyNode.backlogItem().getStoryPoint())
            .sum();
    return StoryMapTreeResponse.ReleaseSliceNode.builder()
        .id(String.valueOf(sliceNode.slice().getId()))
        .name(sliceNode.slice().getName())
        .description(sliceNode.slice().getDescription())
        .displayOrder(sliceNode.slice().getDisplayOrder())
        .storyCount(stories.size())
        .totalStoryPoints(totalStoryPoints)
        .stories(stories)
        .build();
  }

  StoryMapTaskResponse toTaskResponse(StoryMapTask task) {
    return StoryMapTaskResponse.builder()
        .id(task.getId())
        .activityId(String.valueOf(task.getActivityId()))
        .name(task.getName())
        .description(task.getDescription())
        .expectedOutcome(task.getExpectedOutcome())
        .painPoint(task.getPainPoint())
        .opportunity(task.getOpportunity())
        .displayOrder(task.getDisplayOrder())
        .createdAt(task.getCreatedAt())
        .updatedAt(task.getUpdatedAt())
        .build();
  }

  private StoryMapTreeResponse.StoryNode toStoryNode(StoryMapTreeData.StoryNode storyNode) {
    return StoryMapTreeResponse.StoryNode.builder()
        .placementId(String.valueOf(storyNode.placement().getId()))
        .backlogItemId(String.valueOf(storyNode.placement().getBacklogItemId()))
        .title(storyNode.backlogItem().getTitle())
        .storyPoint(storyNode.backlogItem().getStoryPoint())
        .status(storyNode.backlogItem().getStatus().name())
        .statusLabel(storyNode.backlogItem().getStatus().label())
        .displayOrder(storyNode.placement().getDisplayOrder())
        .build();
  }

  StoryMapTreeResponse toTreeResponse(StoryMapTreeData data) {
    StoryMap map = data.storyMap();
    List<StoryMapTreeResponse.ActivityNode> activities =
        data.activities().stream()
            .map(
                activityNode ->
                    StoryMapTreeResponse.ActivityNode.builder()
                        .id(String.valueOf(activityNode.activity().getId()))
                        .name(activityNode.activity().getName())
                        .description(activityNode.activity().getDescription())
                        .personaId(activityNode.activity().getPersonaId() == null ? null : String.valueOf(activityNode.activity().getPersonaId()))
                        .displayOrder(activityNode.activity().getDisplayOrder())
                        .tasks(
                            activityNode.tasks().stream()
                                .map(
                                    taskNode ->
                                        StoryMapTreeResponse.TaskNode.builder()
                                            .id(String.valueOf(taskNode.task().getId()))
                                            .name(taskNode.task().getName())
                                            .description(taskNode.task().getDescription())
                                            .expectedOutcome(
                                                taskNode.task().getExpectedOutcome())
                                            .painPoint(taskNode.task().getPainPoint())
                                            .opportunity(taskNode.task().getOpportunity())
                                            .displayOrder(taskNode.task().getDisplayOrder())
                                            .stories(
                                                taskNode.stories().stream()
                                                    .map(this::toStoryNode)
                                                    .toList())
                                            .build())
                                .toList())
                        .build())
            .toList();
    return StoryMapTreeResponse.builder()
        .id(map.getId())
        .scrumTeamId(String.valueOf(map.getScrumTeamId()))
        .productId(String.valueOf(map.getProductId()))
        .mapName(map.getMapName())
        .description(map.getDescription())
        .status(map.getStatus().name())
        .statusLabel(map.getStatus().label())
        .mapVersion(map.getMapVersion())
        .creatorEmployeeId(String.valueOf(map.getCreatorEmployeeId()))
        .updatedByEmployeeId(String.valueOf(map.getUpdatedByEmployeeId()))
        .createdAt(map.getCreatedAt())
        .updatedAt(map.getUpdatedAt())
        .personaIds(
            data.personas().stream().map(persona -> String.valueOf(persona.getPersonaId())).toList())
        .activities(activities)
        .releaseSlices(data.releaseSlices().stream().map(this::toReleaseSliceNode).toList())
        .build();
  }
}
