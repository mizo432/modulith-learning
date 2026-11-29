package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.spi.UndecidedItem;
import undecided.supporting.snowflake.SnowflakeId;

@RestController
class UndecidedItemQueryController {

  private final UndecidedItemQueryService undecidedItemQueryService;
  private final UndecidedItemResponseConverter undecidedItemResponseConverter;

  UndecidedItemQueryController(
      UndecidedItemQueryService undecidedItemQueryService,
      UndecidedItemResponseConverter undecidedItemResponseConverter) {
    this.undecidedItemQueryService = undecidedItemQueryService;
    this.undecidedItemResponseConverter = undecidedItemResponseConverter;
  }

  @GetMapping("/api/v1/undecided-items")
  @Transactional(readOnly = true)
  List<UndecidedItemResponse> getUndecidedItems(@RequestParam String scrumTeamId) {
    SnowflakeId teamId = SnowflakeId.of(Long.parseLong(scrumTeamId));
    List<UndecidedItem> items = undecidedItemQueryService.findByScrumTeamId(teamId);
    return items.stream()
        .map(undecidedItemResponseConverter::toUndecidedItemResponse)
        .toList();
  }

  @GetMapping("/api/v1/undecided-items/{id}")
  @Transactional(readOnly = true)
  UndecidedItemResponse getUndecidedItem(@PathVariable String id) {
    SnowflakeId undecidedItemId = SnowflakeId.of(Long.parseLong(id));
    UndecidedItem item =
        undecidedItemQueryService
            .findById(undecidedItemId)
            .orElseThrow(() -> new IllegalArgumentException("Undecided item not found: " + undecidedItemId));
    return undecidedItemResponseConverter.toUndecidedItemResponse(item);
  }
}
