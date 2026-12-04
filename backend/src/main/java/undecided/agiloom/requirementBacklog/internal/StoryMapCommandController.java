package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.Valid;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.spi.StoryMapStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Mapコマンドコントローラ（UC-BL-023 第1段・第2段）。作成・更新・削除・並べ替えを扱います。 */
@RestController
@RequestMapping("/api/v1")
class StoryMapCommandController {

  private final StoryMapCommandService storyMapCommandService;
  private final StoryMapActivityCommandService storyMapActivityCommandService;
  private final StoryMapTaskCommandService storyMapTaskCommandService;
  private final StoryMapStoryCommandService storyMapStoryCommandService;
  private final StoryMapPersonaCommandService storyMapPersonaCommandService;
  private final StoryMapReleaseSliceCommandService storyMapReleaseSliceCommandService;
  private final ReleaseSliceStoryCommandService releaseSliceStoryCommandService;
  private final StoryMapQueryService storyMapQueryService;
  private final StoryMapResponseConverter converter;

  StoryMapCommandController(
      StoryMapCommandService storyMapCommandService,
      StoryMapActivityCommandService storyMapActivityCommandService,
      StoryMapTaskCommandService storyMapTaskCommandService,
      StoryMapStoryCommandService storyMapStoryCommandService,
      StoryMapPersonaCommandService storyMapPersonaCommandService,
      StoryMapReleaseSliceCommandService storyMapReleaseSliceCommandService,
      ReleaseSliceStoryCommandService releaseSliceStoryCommandService,
      StoryMapQueryService storyMapQueryService,
      StoryMapResponseConverter converter) {
    this.storyMapCommandService = storyMapCommandService;
    this.storyMapActivityCommandService = storyMapActivityCommandService;
    this.storyMapTaskCommandService = storyMapTaskCommandService;
    this.storyMapStoryCommandService = storyMapStoryCommandService;
    this.storyMapPersonaCommandService = storyMapPersonaCommandService;
    this.storyMapReleaseSliceCommandService = storyMapReleaseSliceCommandService;
    this.releaseSliceStoryCommandService = releaseSliceStoryCommandService;
    this.storyMapQueryService = storyMapQueryService;
    this.converter = converter;
  }

  @PostMapping("/story-maps")
  ResponseEntity<StoryMapResponse> createStoryMap(@Valid @RequestBody CreateStoryMapRequest request) {
    SnowflakeId storyMapId =
        storyMapCommandService.execute(
            CreateStoryMapCommand.builder()
                .scrumTeamId(idOf(request.getScrumTeamId()))
                .productId(idOf(request.getProductId()))
                .mapName(request.getMapName())
                .description(request.getDescription())
                .actorEmployeeId(idOf(request.getActorEmployeeId()))
                .build());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(converter.toStoryMapResponse(storyMapQueryService.findById(storyMapId)));
  }

  @PutMapping("/story-maps/{storyMapId}")
  ResponseEntity<StoryMapTreeResponse> updateStoryMap(
      @PathVariable String storyMapId, @Valid @RequestBody UpdateStoryMapRequest request) {
    SnowflakeId actor = idOf(request.getActorEmployeeId());
    storyMapCommandService.execute(
        UpdateStoryMapCommand.builder()
            .storyMapId(idOf(storyMapId))
            .mapName(request.getMapName())
            .description(request.getDescription())
            .status(StoryMapStatus.valueOf(request.getStatus()))
            .actorEmployeeId(actor)
            .build());
    return ResponseEntity.ok(converter.toTreeResponse(storyMapQueryService.getTree(idOf(storyMapId), actor)));
  }

  @PostMapping("/story-maps/{storyMapId}/publish")
  ResponseEntity<StoryMapResponse> publishStoryMap(
      @PathVariable String storyMapId, @Valid @RequestBody PublishStoryMapRequest request) {
    storyMapCommandService.execute(
        PublishStoryMapCommand.builder()
            .storyMapId(idOf(storyMapId))
            .actorEmployeeId(idOf(request.getActorEmployeeId()))
            .build());
    return ResponseEntity.ok(
        converter.toStoryMapResponse(storyMapQueryService.findById(idOf(storyMapId))));
  }

  @PostMapping("/story-maps/{storyMapId}/versions")
  ResponseEntity<StoryMapResponse> createStoryMapVersion(
      @PathVariable String storyMapId,
      @Valid @RequestBody CreateStoryMapVersionRequest request) {
    SnowflakeId newStoryMapId =
        storyMapCommandService.execute(
            CreateStoryMapVersionCommand.builder()
                .storyMapId(idOf(storyMapId))
                .actorEmployeeId(idOf(request.getActorEmployeeId()))
                .build());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(converter.toStoryMapResponse(storyMapQueryService.findById(newStoryMapId)));
  }

  @DeleteMapping("/story-maps/{storyMapId}")
  ResponseEntity<Void> deleteStoryMap(
      @PathVariable String storyMapId, @Valid @RequestBody DeleteStoryMapRequest request) {
    storyMapCommandService.execute(
        DeleteStoryMapCommand.builder()
            .storyMapId(idOf(storyMapId))
            .actorEmployeeId(idOf(request.getActorEmployeeId()))
            .build());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/story-maps/{storyMapId}/activities")
  ResponseEntity<StoryMapActivityResponse> addActivity(
      @PathVariable String storyMapId, @Valid @RequestBody AddStoryMapActivityRequest request) {
    SnowflakeId activityId =
        storyMapActivityCommandService.execute(
            AddStoryMapActivityCommand.builder()
                .storyMapId(idOf(storyMapId))
                .name(request.getName())
                .description(request.getDescription())
                .personaId(idOfOrNull(request.getPersonaId()))
                .actorEmployeeId(idOf(request.getActorEmployeeId()))
                .build());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(converter.toActivityResponse(storyMapQueryService.findActivityById(activityId)));
  }

  @PutMapping("/story-map-activities/{activityId}")
  ResponseEntity<StoryMapActivityResponse> updateActivity(
      @PathVariable String activityId, @Valid @RequestBody UpdateStoryMapActivityRequest request) {
    storyMapActivityCommandService.execute(
        UpdateStoryMapActivityCommand.builder()
            .activityId(idOf(activityId))
            .name(request.getName())
            .description(request.getDescription())
            .personaId(idOfOrNull(request.getPersonaId()))
            .actorEmployeeId(idOf(request.getActorEmployeeId()))
            .build());
    return ResponseEntity.ok(converter.toActivityResponse(storyMapQueryService.findActivityById(idOf(activityId))));
  }

  @DeleteMapping("/story-map-activities/{activityId}")
  ResponseEntity<Void> deleteActivity(
      @PathVariable String activityId, @Valid @RequestBody DeleteStoryMapActivityRequest request) {
    storyMapActivityCommandService.execute(
        DeleteStoryMapActivityCommand.builder()
            .activityId(idOf(activityId))
            .actorEmployeeId(idOf(request.getActorEmployeeId()))
            .build());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/story-maps/{storyMapId}/activities/reorder")
  ResponseEntity<StoryMapTreeResponse> reorderActivities(
      @PathVariable String storyMapId, @Valid @RequestBody StoryMapReorderRequest request) {
    SnowflakeId actor = idOf(request.getActorEmployeeId());
    storyMapActivityCommandService.execute(
        ReorderStoryMapActivitiesCommand.builder()
            .storyMapId(idOf(storyMapId))
            .activityIds(idList(request.getOrderedIds()))
            .actorEmployeeId(actor)
            .build());
    return ResponseEntity.ok(converter.toTreeResponse(storyMapQueryService.getTree(idOf(storyMapId), actor)));
  }

  @PostMapping("/story-map-activities/{activityId}/tasks")
  ResponseEntity<StoryMapTaskResponse> addTask(
      @PathVariable String activityId, @Valid @RequestBody AddStoryMapTaskRequest request) {
    SnowflakeId taskId =
        storyMapTaskCommandService.execute(
            AddStoryMapTaskCommand.builder()
                .activityId(idOf(activityId))
                .name(request.getName())
                .description(request.getDescription())
                .expectedOutcome(request.getExpectedOutcome())
                .painPoint(request.getPainPoint())
                .opportunity(request.getOpportunity())
                .actorEmployeeId(idOf(request.getActorEmployeeId()))
                .build());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(converter.toTaskResponse(storyMapQueryService.findTaskById(taskId)));
  }

  @PutMapping("/story-map-tasks/{taskId}")
  ResponseEntity<StoryMapTaskResponse> updateTask(
      @PathVariable String taskId, @Valid @RequestBody UpdateStoryMapTaskRequest request) {
    storyMapTaskCommandService.execute(
        UpdateStoryMapTaskCommand.builder()
            .taskId(idOf(taskId))
            .name(request.getName())
            .description(request.getDescription())
            .expectedOutcome(request.getExpectedOutcome())
            .painPoint(request.getPainPoint())
            .opportunity(request.getOpportunity())
            .targetActivityId(idOf(request.getActivityId()))
            .actorEmployeeId(idOf(request.getActorEmployeeId()))
            .build());
    return ResponseEntity.ok(converter.toTaskResponse(storyMapQueryService.findTaskById(idOf(taskId))));
  }

  @DeleteMapping("/story-map-tasks/{taskId}")
  ResponseEntity<Void> deleteTask(
      @PathVariable String taskId, @Valid @RequestBody DeleteStoryMapTaskRequest request) {
    storyMapTaskCommandService.execute(
        DeleteStoryMapTaskCommand.builder()
            .taskId(idOf(taskId))
            .actorEmployeeId(idOf(request.getActorEmployeeId()))
            .build());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/story-map-activities/{activityId}/tasks/reorder")
  ResponseEntity<StoryMapTreeResponse> reorderTasks(
      @PathVariable String activityId, @Valid @RequestBody StoryMapReorderRequest request) {
    SnowflakeId actor = idOf(request.getActorEmployeeId());
    storyMapTaskCommandService.execute(
        ReorderStoryMapTasksCommand.builder()
            .activityId(idOf(activityId))
            .taskIds(idList(request.getOrderedIds()))
            .actorEmployeeId(actor)
            .build());
    return ResponseEntity.ok(converter.toTreeResponse(storyMapQueryService.getTreeByActivityId(idOf(activityId), actor)));
  }

  @PostMapping("/story-map-tasks/{taskId}/stories")
  ResponseEntity<StoryMapTreeResponse> placeStory(
      @PathVariable String taskId, @Valid @RequestBody PlaceStoryMapStoryRequest request) {
    SnowflakeId actor = idOf(request.getActorEmployeeId());
    storyMapStoryCommandService.execute(
        PlaceStoryMapStoryCommand.builder()
            .taskId(idOf(taskId))
            .backlogItemId(idOf(request.getBacklogItemId()))
            .actorEmployeeId(actor)
            .build());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(converter.toTreeResponse(storyMapQueryService.getTreeByTaskId(idOf(taskId), actor)));
  }

  @PutMapping("/story-map-stories/{placementId}")
  ResponseEntity<StoryMapTreeResponse> moveStory(
      @PathVariable String placementId, @Valid @RequestBody MoveStoryMapStoryRequest request) {
    SnowflakeId actor = idOf(request.getActorEmployeeId());
    storyMapStoryCommandService.execute(
        MoveStoryMapStoryCommand.builder()
            .placementId(idOf(placementId))
            .targetTaskId(idOf(request.getTaskId()))
            .actorEmployeeId(actor)
            .build());
    return ResponseEntity.ok(
        converter.toTreeResponse(storyMapQueryService.getTreeByPlacementId(idOf(placementId), actor)));
  }

  @DeleteMapping("/story-map-stories/{placementId}")
  ResponseEntity<Void> removeStory(
      @PathVariable String placementId, @Valid @RequestBody DeleteStoryMapStoryRequest request) {
    storyMapStoryCommandService.execute(
        RemoveStoryMapStoryCommand.builder()
            .placementId(idOf(placementId))
            .actorEmployeeId(idOf(request.getActorEmployeeId()))
            .build());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/story-map-tasks/{taskId}/stories/reorder")
  ResponseEntity<StoryMapTreeResponse> reorderStories(
      @PathVariable String taskId, @Valid @RequestBody StoryMapReorderRequest request) {
    SnowflakeId actor = idOf(request.getActorEmployeeId());
    storyMapStoryCommandService.execute(
        ReorderStoryMapStoriesCommand.builder()
            .taskId(idOf(taskId))
            .placementIds(idList(request.getOrderedIds()))
            .actorEmployeeId(actor)
            .build());
    return ResponseEntity.ok(converter.toTreeResponse(storyMapQueryService.getTreeByTaskId(idOf(taskId), actor)));
  }

  @PostMapping("/story-maps/{storyMapId}/release-slices")
  ResponseEntity<StoryMapReleaseSliceResponse> addReleaseSlice(
      @PathVariable String storyMapId, @Valid @RequestBody AddStoryMapReleaseSliceRequest request) {
    SnowflakeId sliceId =
        storyMapReleaseSliceCommandService.execute(
            AddStoryMapReleaseSliceCommand.builder()
                .storyMapId(idOf(storyMapId))
                .name(request.getName())
                .description(request.getDescription())
                .actorEmployeeId(idOf(request.getActorEmployeeId()))
                .build());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(converter.toReleaseSliceResponse(storyMapQueryService.findReleaseSliceById(sliceId)));
  }

  @PutMapping("/story-map-release-slices/{sliceId}")
  ResponseEntity<StoryMapReleaseSliceResponse> updateReleaseSlice(
      @PathVariable String sliceId, @Valid @RequestBody UpdateStoryMapReleaseSliceRequest request) {
    storyMapReleaseSliceCommandService.execute(
        UpdateStoryMapReleaseSliceCommand.builder()
            .sliceId(idOf(sliceId))
            .name(request.getName())
            .description(request.getDescription())
            .actorEmployeeId(idOf(request.getActorEmployeeId()))
            .build());
    return ResponseEntity.ok(
        converter.toReleaseSliceResponse(storyMapQueryService.findReleaseSliceById(idOf(sliceId))));
  }

  @DeleteMapping("/story-map-release-slices/{sliceId}")
  ResponseEntity<Void> deleteReleaseSlice(
      @PathVariable String sliceId, @Valid @RequestBody DeleteStoryMapReleaseSliceRequest request) {
    storyMapReleaseSliceCommandService.execute(
        DeleteStoryMapReleaseSliceCommand.builder()
            .sliceId(idOf(sliceId))
            .actorEmployeeId(idOf(request.getActorEmployeeId()))
            .build());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/story-maps/{storyMapId}/release-slices/reorder")
  ResponseEntity<StoryMapTreeResponse> reorderReleaseSlices(
      @PathVariable String storyMapId, @Valid @RequestBody StoryMapReorderRequest request) {
    SnowflakeId actor = idOf(request.getActorEmployeeId());
    storyMapReleaseSliceCommandService.execute(
        ReorderStoryMapReleaseSlicesCommand.builder()
            .storyMapId(idOf(storyMapId))
            .sliceIds(idList(request.getOrderedIds()))
            .actorEmployeeId(actor)
            .build());
    return ResponseEntity.ok(converter.toTreeResponse(storyMapQueryService.getTree(idOf(storyMapId), actor)));
  }

  @PostMapping("/story-map-release-slices/{sliceId}/stories")
  ResponseEntity<StoryMapTreeResponse> assignStoryToSlice(
      @PathVariable String sliceId, @Valid @RequestBody AssignReleaseSliceStoryRequest request) {
    SnowflakeId actor = idOf(request.getActorEmployeeId());
    releaseSliceStoryCommandService.execute(
        AssignReleaseSliceStoryCommand.builder()
            .sliceId(idOf(sliceId))
            .backlogItemId(idOf(request.getBacklogItemId()))
            .actorEmployeeId(actor)
            .build());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(converter.toTreeResponse(storyMapQueryService.getTreeBySliceId(idOf(sliceId), actor)));
  }

  @PutMapping("/release-slice-stories/{assignmentId}")
  ResponseEntity<StoryMapTreeResponse> moveAssignment(
      @PathVariable String assignmentId, @Valid @RequestBody MoveReleaseSliceStoryRequest request) {
    SnowflakeId actor = idOf(request.getActorEmployeeId());
    releaseSliceStoryCommandService.execute(
        MoveReleaseSliceStoryCommand.builder()
            .assignmentId(idOf(assignmentId))
            .targetSliceId(idOf(request.getReleaseSliceId()))
            .actorEmployeeId(actor)
            .build());
    return ResponseEntity.ok(
        converter.toTreeResponse(storyMapQueryService.getTreeByAssignmentId(idOf(assignmentId), actor)));
  }

  @DeleteMapping("/release-slice-stories/{assignmentId}")
  ResponseEntity<Void> removeAssignment(
      @PathVariable String assignmentId, @Valid @RequestBody DeleteReleaseSliceStoryRequest request) {
    releaseSliceStoryCommandService.execute(
        RemoveReleaseSliceStoryCommand.builder()
            .assignmentId(idOf(assignmentId))
            .actorEmployeeId(idOf(request.getActorEmployeeId()))
            .build());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/story-maps/{storyMapId}/personas")
  ResponseEntity<StoryMapTreeResponse> setPersona(
      @PathVariable String storyMapId, @Valid @RequestBody SetStoryMapPersonaRequest request) {
    SnowflakeId actor = idOf(request.getActorEmployeeId());
    storyMapPersonaCommandService.execute(
        SetStoryMapPersonaCommand.builder()
            .storyMapId(idOf(storyMapId))
            .personaId(idOf(request.getPersonaId()))
            .actorEmployeeId(actor)
            .build());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(converter.toTreeResponse(storyMapQueryService.getTree(idOf(storyMapId), actor)));
  }

  @DeleteMapping("/story-maps/{storyMapId}/personas")
  ResponseEntity<StoryMapTreeResponse> removePersona(
      @PathVariable String storyMapId, @Valid @RequestBody RemoveStoryMapPersonaRequest request) {
    SnowflakeId actor = idOf(request.getActorEmployeeId());
    storyMapPersonaCommandService.execute(
        RemoveStoryMapPersonaCommand.builder()
            .storyMapId(idOf(storyMapId))
            .personaId(idOf(request.getPersonaId()))
            .actorEmployeeId(actor)
            .build());
    return ResponseEntity.ok(converter.toTreeResponse(storyMapQueryService.getTree(idOf(storyMapId), actor)));
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }

  private static @Nullable SnowflakeId idOfOrNull(@Nullable String value) {
    return value == null || value.isBlank() ? null : idOf(value);
  }

  private static List<SnowflakeId> idList(List<String> values) {
    return values.stream().map(StoryMapCommandController::idOf).toList();
  }
}
