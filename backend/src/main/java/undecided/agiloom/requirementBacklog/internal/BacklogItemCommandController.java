package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.Valid;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import undecided.agiloom.requirementBacklog.spi.AcceptanceCriterion;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemComment;
import undecided.supporting.snowflake.SnowflakeId;

@RestController
class BacklogItemCommandController {

  private final CreateBacklogItemCommandService createBacklogItemCommandService;
  private final UpdateBacklogItemCommandService updateBacklogItemCommandService;
  private final ChangeBacklogItemStatusCommandService changeBacklogItemStatusCommandService;
  private final EstimateBacklogItemCommandService estimateBacklogItemCommandService;
  private final SplitBacklogItemCommandService splitBacklogItemCommandService;
  private final AssignBacklogItemSprintCommandService assignBacklogItemSprintCommandService;
  private final AddBacklogItemCommentCommandService addBacklogItemCommentCommandService;
  private final DeleteBacklogItemCommentCommandService deleteBacklogItemCommentCommandService;
  private final UpdateBacklogItemCommentCommandService updateBacklogItemCommentCommandService;
  private final BacklogItemQueryService backlogItemQueryService;
  private final BacklogItemResponseConverter backlogItemResponseConverter;
  private final AttachDocumentCommandService attachDocumentCommandService;
  private final DetachDocumentCommandService detachDocumentCommandService;
  private final AddBacklogItemDependencyCommandService addBacklogItemDependencyCommandService;
  private final RemoveBacklogItemDependencyCommandService removeBacklogItemDependencyCommandService;
  private final BacklogItemDependencyQueryService backlogItemDependencyQueryService;
  private final SetBacklogHierarchyCommandService setBacklogHierarchyCommandService;
  private final RemoveBacklogHierarchyCommandService removeBacklogHierarchyCommandService;
  private final BacklogHierarchyQueryService backlogHierarchyQueryService;
  private final RegisterBusinessRuleCommandService registerBusinessRuleCommandService;
  private final DefineAcceptanceCriterionCommandService defineAcceptanceCriterionCommandService;
  private final CompleteBacklogRefinementCommandService completeBacklogRefinementCommandService;

  BacklogItemCommandController(
      CreateBacklogItemCommandService createBacklogItemCommandService,
      UpdateBacklogItemCommandService updateBacklogItemCommandService,
      ChangeBacklogItemStatusCommandService changeBacklogItemStatusCommandService,
      EstimateBacklogItemCommandService estimateBacklogItemCommandService,
      SplitBacklogItemCommandService splitBacklogItemCommandService,
      AssignBacklogItemSprintCommandService assignBacklogItemSprintCommandService,
      AddBacklogItemCommentCommandService addBacklogItemCommentCommandService,
      DeleteBacklogItemCommentCommandService deleteBacklogItemCommentCommandService,
      UpdateBacklogItemCommentCommandService updateBacklogItemCommentCommandService,
      BacklogItemQueryService backlogItemQueryService,
      BacklogItemResponseConverter backlogItemResponseConverter,
      AttachDocumentCommandService attachDocumentCommandService,
      DetachDocumentCommandService detachDocumentCommandService,
      AddBacklogItemDependencyCommandService addBacklogItemDependencyCommandService,
      RemoveBacklogItemDependencyCommandService removeBacklogItemDependencyCommandService,
      BacklogItemDependencyQueryService backlogItemDependencyQueryService,
      SetBacklogHierarchyCommandService setBacklogHierarchyCommandService,
      RemoveBacklogHierarchyCommandService removeBacklogHierarchyCommandService,
      BacklogHierarchyQueryService backlogHierarchyQueryService,
      RegisterBusinessRuleCommandService registerBusinessRuleCommandService,
      DefineAcceptanceCriterionCommandService defineAcceptanceCriterionCommandService,
      CompleteBacklogRefinementCommandService completeBacklogRefinementCommandService) {
    this.createBacklogItemCommandService = createBacklogItemCommandService;
    this.updateBacklogItemCommandService = updateBacklogItemCommandService;
    this.changeBacklogItemStatusCommandService = changeBacklogItemStatusCommandService;
    this.estimateBacklogItemCommandService = estimateBacklogItemCommandService;
    this.splitBacklogItemCommandService = splitBacklogItemCommandService;
    this.assignBacklogItemSprintCommandService = assignBacklogItemSprintCommandService;
    this.addBacklogItemCommentCommandService = addBacklogItemCommentCommandService;
    this.deleteBacklogItemCommentCommandService = deleteBacklogItemCommentCommandService;
    this.updateBacklogItemCommentCommandService = updateBacklogItemCommentCommandService;
    this.backlogItemQueryService = backlogItemQueryService;
    this.backlogItemResponseConverter = backlogItemResponseConverter;
    this.attachDocumentCommandService = attachDocumentCommandService;
    this.detachDocumentCommandService = detachDocumentCommandService;
    this.addBacklogItemDependencyCommandService = addBacklogItemDependencyCommandService;
    this.removeBacklogItemDependencyCommandService = removeBacklogItemDependencyCommandService;
    this.backlogItemDependencyQueryService = backlogItemDependencyQueryService;
    this.setBacklogHierarchyCommandService = setBacklogHierarchyCommandService;
    this.removeBacklogHierarchyCommandService = removeBacklogHierarchyCommandService;
    this.backlogHierarchyQueryService = backlogHierarchyQueryService;
    this.registerBusinessRuleCommandService = registerBusinessRuleCommandService;
    this.defineAcceptanceCriterionCommandService = defineAcceptanceCriterionCommandService;
    this.completeBacklogRefinementCommandService = completeBacklogRefinementCommandService;
  }

  @PostMapping("/api/v1/backlog-items/{backlogItemId}/attachments")
  ResponseEntity<BacklogItemAttachmentResponse> attachDocument(
      @PathVariable String backlogItemId,
      @RequestParam("file") MultipartFile file,
      @RequestParam(value = "uploaderEmployeeId", required = false) String uploaderEmployeeId,
      @RequestParam(value = "uploaderName", required = false) String uploaderName,
      @RequestParam(value = "seriesId", required = false) String seriesId) {
    SnowflakeId itemId = SnowflakeId.of(Long.parseLong(backlogItemId));
    SnowflakeId documentId =
        attachDocumentCommandService.execute(
            AttachDocumentCommand.builder()
                .backlogItemId(itemId)
                .fileName(file.getOriginalFilename())
                .contentType(file.getContentType())
                .fileSize(file.getSize())
                .content(inputStreamOf(file))
                .uploaderEmployeeId(
                    uploaderEmployeeId == null || uploaderEmployeeId.isEmpty()
                        ? null
                        : SnowflakeId.of(Long.parseLong(uploaderEmployeeId)))
                .uploaderName(uploaderName)
                .seriesId(
                    seriesId == null || seriesId.isEmpty()
                        ? null
                        : SnowflakeId.of(Long.parseLong(seriesId)))
                .build());
    BacklogItemAttachmentResponse response =
        backlogItemQueryService.findAttachments(itemId).stream()
            .filter(attachment -> attachment.getDocumentId().equals(documentId))
            .findFirst()
            .orElseThrow();
    return ResponseEntity.ok(response);
  }

  @DeleteMapping("/api/v1/backlog-items/{backlogItemId}/attachments/{documentId}")
  ResponseEntity<Void> detachDocument(
      @PathVariable String backlogItemId,
      @PathVariable String documentId,
      @RequestParam("actorEmployeeId") String actorEmployeeId) {
    detachDocumentCommandService.execute(
        DetachDocumentCommand.builder()
            .backlogItemId(SnowflakeId.of(Long.parseLong(backlogItemId)))
            .documentId(SnowflakeId.of(Long.parseLong(documentId)))
            .actorEmployeeId(SnowflakeId.of(Long.parseLong(actorEmployeeId)))
            .build());
    return ResponseEntity.noContent().build();
  }

  private static InputStream inputStreamOf(MultipartFile file) {
    try {
      return file.getInputStream();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @PostMapping("/api/v1/scrum-teams/{scrumTeamId}/backlog-items")
  ResponseEntity<BacklogItemResponse> createBacklogItem(
      @PathVariable String scrumTeamId, @Valid @RequestBody CreateBacklogItemRequest request) {
    CreateBacklogItemCommand command =
        CreateBacklogItemCommand.builder()
            .scrumTeamId(SnowflakeId.of(Long.parseLong(scrumTeamId)))
            .title(request.getTitle())
            .description(request.getDescription())
            .priority(request.getPriority())
            .creatorEmployeeId(request.getCreatorEmployeeId())
            .creatorName(request.getCreatorName())
            .sprintId(
                request.getSprintId() != null
                    ? SnowflakeId.of(Long.parseLong(request.getSprintId()))
                    : null)
            .build();

    SnowflakeId id = createBacklogItemCommandService.execute(command);
    return ResponseEntity.ok(findItemResponse(id));
  }

  @PatchMapping("/api/v1/backlog-items/{backlogItemId}")
  ResponseEntity<BacklogItemResponse> updateBacklogItem(
      @PathVariable String backlogItemId, @Valid @RequestBody UpdateBacklogItemRequest request) {
    SnowflakeId id = SnowflakeId.of(Long.parseLong(backlogItemId));
    updateBacklogItemCommandService.execute(
        UpdateBacklogItemCommand.builder()
            .backlogItemId(id)
            .title(request.getTitle())
            .description(request.getDescription())
            .priority(request.getPriority())
            .sprintId(
                request.getSprintId() != null
                    ? SnowflakeId.of(Long.parseLong(request.getSprintId()))
                    : null)
            .value(request.getValue())
            .build());
    return ResponseEntity.ok(findItemResponse(id));
  }

  @DeleteMapping("/api/v1/backlog-items/{backlogItemId}")
  ResponseEntity<Void> deleteBacklogItem(@PathVariable String backlogItemId) {
    updateBacklogItemCommandService.delete(SnowflakeId.of(Long.parseLong(backlogItemId)));
    return ResponseEntity.noContent().build();
  }

  private BacklogItemResponse findItemResponse(SnowflakeId id) {
    BacklogItem backlogItem = backlogItemQueryService.findById(id).orElseThrow();
    return backlogItemResponseConverter.toBacklogItemResponse(backlogItem);
  }

  @PatchMapping("/api/v1/backlog-items/{backlogItemId}/status")
  ResponseEntity<BacklogItemResponse> changeBacklogItemStatus(
      @PathVariable String backlogItemId,
      @Valid @RequestBody ChangeBacklogItemStatusRequest request) {
    SnowflakeId id = SnowflakeId.of(Long.parseLong(backlogItemId));
    changeBacklogItemStatusCommandService.execute(
        ChangeBacklogItemStatusCommand.builder()
            .backlogItemId(id)
            .targetStatus(request.getStatus())
            .actorEmployeeId(request.getActorEmployeeId())
            .build());
    return ResponseEntity.ok(findItemResponse(id));
  }

  @PatchMapping("/api/v1/backlog-items/{backlogItemId}/estimate")
  ResponseEntity<BacklogItemResponse> estimateBacklogItem(
      @PathVariable String backlogItemId,
      @Valid @RequestBody EstimateBacklogItemRequest request) {
    SnowflakeId id = SnowflakeId.of(Long.parseLong(backlogItemId));
    estimateBacklogItemCommandService.execute(
        EstimateBacklogItemCommand.builder()
            .backlogItemId(id)
            .storyPoint(request.getStoryPoint())
            .actorEmployeeId(request.getActorEmployeeId())
            .build());
    return ResponseEntity.ok(findItemResponse(id));
  }

  @PostMapping("/api/v1/backlog-items/{backlogItemId}/split")
  ResponseEntity<SplitBacklogItemResponse> splitBacklogItem(
      @PathVariable String backlogItemId, @Valid @RequestBody SplitBacklogItemRequest request) {
    SnowflakeId id = SnowflakeId.of(Long.parseLong(backlogItemId));
    List<SplitBacklogItemCommand.Child> children =
        request.children() != null
            ? request.children().stream()
                .map(
                    child ->
                        child != null
                            ? new SplitBacklogItemCommand.Child(child.title(), child.storyPoint())
                            : null)
                .toList()
            : null;
    splitBacklogItemCommandService.execute(
        new SplitBacklogItemCommand(id, request.actorEmployeeId(), children));
    BacklogItem parent = backlogItemQueryService.findById(id).orElseThrow();
    List<BacklogItemResponse> childResponses =
        backlogItemQueryService.findByParentItemId(id).stream()
            .map(backlogItemResponseConverter::toBacklogItemResponse)
            .toList();
    return ResponseEntity.ok(
        new SplitBacklogItemResponse(
            backlogItemResponseConverter.toBacklogItemResponse(parent), childResponses));
  }

  @PostMapping("/api/v1/backlog-items/{backlogItemId}/comments")
  ResponseEntity<BacklogItemCommentResponse> addComment(
      @PathVariable String backlogItemId, @Valid @RequestBody AddBacklogItemCommentRequest request) {
    SnowflakeId commentId =
        addBacklogItemCommentCommandService.execute(
            AddBacklogItemCommentCommand.builder()
                .backlogItemId(SnowflakeId.of(Long.parseLong(backlogItemId)))
                .authorEmployeeId(request.getAuthorEmployeeId())
                .authorName(request.getAuthorName())
                .body(request.getBody())
                .parentCommentId(request.getParentCommentId())
                .mentionedEmployeeIds(request.getMentionedEmployeeIds())
                .build());
    BacklogItemComment comment =
        backlogItemQueryService
            .findComments(SnowflakeId.of(Long.parseLong(backlogItemId)))
            .stream()
            .filter(c -> commentId.equals(c.getId()))
            .findFirst()
            .orElseThrow();
    return ResponseEntity.ok(backlogItemResponseConverter.toCommentResponse(comment));
  }

  @DeleteMapping("/api/v1/backlog-items/{backlogItemId}/comments/{commentId}")
  ResponseEntity<Void> deleteComment(
      @PathVariable String backlogItemId,
      @PathVariable String commentId,
      @RequestBody DeleteBacklogItemCommentRequest request) {
    deleteBacklogItemCommentCommandService.execute(
        DeleteBacklogItemCommentCommand.builder()
            .backlogItemId(SnowflakeId.of(Long.parseLong(backlogItemId)))
            .commentId(SnowflakeId.of(Long.parseLong(commentId)))
            .actorEmployeeId(request.getActorEmployeeId())
            .build());
    return ResponseEntity.noContent().build();
  }

  @PatchMapping("/api/v1/backlog-items/{backlogItemId}/comments/{commentId}")
  ResponseEntity<BacklogItemCommentResponse> updateComment(
      @PathVariable String backlogItemId,
      @PathVariable String commentId,
      @Valid @RequestBody UpdateBacklogItemCommentRequest request) {
    updateBacklogItemCommentCommandService.execute(
        UpdateBacklogItemCommentCommand.builder()
            .commentId(SnowflakeId.of(Long.parseLong(commentId)))
            .body(request.getBody())
            .actorEmployeeId(request.getActorEmployeeId())
            .build());
    BacklogItemComment comment =
        backlogItemQueryService
            .findComments(SnowflakeId.of(Long.parseLong(backlogItemId)))
            .stream()
            .filter(c -> SnowflakeId.of(Long.parseLong(commentId)).equals(c.getId()))
            .findFirst()
            .orElseThrow();
    return ResponseEntity.ok(backlogItemResponseConverter.toCommentResponse(comment));
  }

  @PostMapping("/api/v1/backlog-items/{backlogItemId}/sprint-assignment")
  ResponseEntity<BacklogItemResponse> assignSprint(
      @PathVariable String backlogItemId,
      @Valid @RequestBody AssignBacklogItemSprintRequest request) {
    SnowflakeId id = SnowflakeId.of(Long.parseLong(backlogItemId));
    assignBacklogItemSprintCommandService.assign(
        AssignBacklogItemSprintCommand.builder()
            .backlogItemId(id)
            .sprintId(SnowflakeId.of(Long.parseLong(request.getSprintId())))
            .actorEmployeeId(request.getActorEmployeeId())
            .build());
    return ResponseEntity.ok(findItemResponse(id));
  }

  @DeleteMapping("/api/v1/backlog-items/{backlogItemId}/sprint-assignment")
  ResponseEntity<BacklogItemResponse> unassignSprint(
      @PathVariable String backlogItemId,
      @Valid @RequestBody UnassignBacklogItemSprintRequest request) {
    SnowflakeId id = SnowflakeId.of(Long.parseLong(backlogItemId));
    assignBacklogItemSprintCommandService.unassign(
        UnassignBacklogItemSprintCommand.builder()
            .backlogItemId(id)
            .actorEmployeeId(request.getActorEmployeeId())
            .build());
    return ResponseEntity.ok(findItemResponse(id));
  }

  @PostMapping("/api/v1/backlog-items/{backlogItemId}/dependencies")
  ResponseEntity<BacklogItemDependenciesResponse> addDependency(
      @PathVariable String backlogItemId,
      @Valid @RequestBody AddBacklogItemDependencyRequest request) {
    SnowflakeId id = SnowflakeId.of(Long.parseLong(backlogItemId));
    addBacklogItemDependencyCommandService.execute(
        AddBacklogItemDependencyCommand.builder()
            .backlogItemId(id)
            .dependencyItemId(SnowflakeId.of(Long.parseLong(request.getDependencyItemId())))
            .actorEmployeeId(request.getActorEmployeeId())
            .build());
    return ResponseEntity.ok(backlogItemDependencyQueryService.getDependencies(id));
  }

  @DeleteMapping("/api/v1/backlog-items/{backlogItemId}/dependencies/{dependencyItemId}")
  ResponseEntity<BacklogItemDependenciesResponse> removeDependency(
      @PathVariable String backlogItemId,
      @PathVariable String dependencyItemId,
      @Valid @RequestBody RemoveBacklogItemDependencyRequest request) {
    SnowflakeId id = SnowflakeId.of(Long.parseLong(backlogItemId));
    removeBacklogItemDependencyCommandService.execute(
        RemoveBacklogItemDependencyCommand.builder()
            .backlogItemId(id)
            .dependencyItemId(SnowflakeId.of(Long.parseLong(dependencyItemId)))
            .actorEmployeeId(request.getActorEmployeeId())
            .build());
    return ResponseEntity.ok(backlogItemDependencyQueryService.getDependencies(id));
  }

  @PostMapping("/api/v1/backlog-items/{backlogItemId}/business-rule")
  ResponseEntity<BacklogItemResponse> registerBusinessRule(
      @PathVariable String backlogItemId,
      @Valid @RequestBody RegisterBusinessRuleRequest request) {
    BacklogItem item =
        registerBusinessRuleCommandService.execute(
            RegisterBusinessRuleCommand.builder()
                .backlogItemId(SnowflakeId.of(Long.parseLong(backlogItemId)))
                .content(request.getContent())
                .exception(request.getException())
                .acceptanceCriteria(request.getAcceptanceCriteria())
                .actorEmployeeId(request.getActorEmployeeId())
                .build());
    return ResponseEntity.ok(backlogItemResponseConverter.toBacklogItemResponse(item));
  }

  @PostMapping("/api/v1/backlog-items/{backlogItemId}/acceptance-criteria")
  ResponseEntity<AcceptanceCriterionResponse> defineAcceptanceCriterion(
      @PathVariable String backlogItemId,
      @Valid @RequestBody DefineAcceptanceCriterionRequest request) {
    AcceptanceCriterion criterion =
        defineAcceptanceCriterionCommandService.execute(
            DefineAcceptanceCriterionCommand.builder()
                .backlogItemId(SnowflakeId.of(Long.parseLong(backlogItemId)))
                .conditionName(request.getConditionName())
                .description(request.getDescription())
                .scenario(request.getScenario())
                .expectedResult(request.getExpectedResult())
                .actorEmployeeId(request.getActorEmployeeId())
                .build());
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(AcceptanceCriterionResponse.from(criterion));
  }

  @PostMapping("/api/v1/backlog-items/{backlogItemId}/refinement")
  ResponseEntity<BacklogItemResponse> completeRefinement(
      @PathVariable String backlogItemId,
      @Valid @RequestBody CompleteBacklogRefinementRequest request) {
    BacklogItem item =
        completeBacklogRefinementCommandService.execute(
            CompleteBacklogRefinementCommand.builder()
                .backlogItemId(SnowflakeId.of(Long.parseLong(backlogItemId)))
                .actorEmployeeId(request.getActorEmployeeId())
                .build());
    return ResponseEntity.ok(backlogItemResponseConverter.toBacklogItemResponse(item));
  }

  @PostMapping("/api/v1/backlog-items/{backlogItemId}/hierarchy/children")
  ResponseEntity<BacklogHierarchyResponse> setHierarchy(
      @PathVariable String backlogItemId,
      @Valid @RequestBody SetBacklogHierarchyRequest request) {
    SnowflakeId parentId = SnowflakeId.of(Long.parseLong(backlogItemId));
    setBacklogHierarchyCommandService.execute(
        SetBacklogHierarchyCommand.builder()
            .parentItemId(parentId)
            .childItemIds(
                request.getChildItemIds().stream()
                    .map(childId -> SnowflakeId.of(Long.parseLong(childId)))
                    .toList())
            .actorEmployeeId(request.getActorEmployeeId())
            .build());
    return ResponseEntity.ok(backlogHierarchyQueryService.getHierarchy(parentId));
  }

  @DeleteMapping("/api/v1/backlog-items/{backlogItemId}/hierarchy/children/{childItemId}")
  ResponseEntity<BacklogHierarchyResponse> removeHierarchy(
      @PathVariable String backlogItemId,
      @PathVariable String childItemId,
      @Valid @RequestBody RemoveBacklogHierarchyRequest request) {
    SnowflakeId parentId = SnowflakeId.of(Long.parseLong(backlogItemId));
    removeBacklogHierarchyCommandService.execute(
        RemoveBacklogHierarchyCommand.builder()
            .parentItemId(parentId)
            .childItemId(SnowflakeId.of(Long.parseLong(childItemId)))
            .actorEmployeeId(request.getActorEmployeeId())
            .build());
    return ResponseEntity.ok(backlogHierarchyQueryService.getHierarchy(parentId));
  }
}
