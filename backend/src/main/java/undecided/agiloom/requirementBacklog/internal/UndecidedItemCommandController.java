package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.spi.UndecidedItem;
import undecided.supporting.snowflake.SnowflakeId;

@RestController
class UndecidedItemCommandController {

  private final CreateUndecidedItemCommandService createUndecidedItemCommandService;
  private final UndecidedItemQueryService undecidedItemQueryService;
  private final UndecidedItemResponseConverter undecidedItemResponseConverter;

  UndecidedItemCommandController(
      CreateUndecidedItemCommandService createUndecidedItemCommandService,
      UndecidedItemQueryService undecidedItemQueryService,
      UndecidedItemResponseConverter undecidedItemResponseConverter) {
    this.createUndecidedItemCommandService = createUndecidedItemCommandService;
    this.undecidedItemQueryService = undecidedItemQueryService;
    this.undecidedItemResponseConverter = undecidedItemResponseConverter;
  }

  @PostMapping("/api/v1/undecided-items")
  ResponseEntity<UndecidedItemResponse> createUndecidedItem(
      @Valid @RequestBody CreateUndecidedItemRequest request) {
    CreateUndecidedItemCommand command =
        CreateUndecidedItemCommand.builder()
            .scrumTeamId(SnowflakeId.of(Long.parseLong(request.getScrumTeamId())))
            .title(request.getTitle())
            .category(request.getCategory())
            .details(request.getDetails())
            .actorEmployeeId(SnowflakeId.of(Long.parseLong(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = createUndecidedItemCommandService.execute(command);
    UndecidedItem item = undecidedItemQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(201)
        .body(undecidedItemResponseConverter.toUndecidedItemResponse(item));
  }
}
