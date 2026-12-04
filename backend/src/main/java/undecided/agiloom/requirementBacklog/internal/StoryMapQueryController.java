package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.supporting.snowflake.SnowflakeId;

/** Story Mapクエリコントローラ（UC-BL-023）。一覧・ツリー（SCR-007）と変更履歴の取得を扱います。 */
@RestController
@RequestMapping("/api/v1")
class StoryMapQueryController {

  private final StoryMapQueryService storyMapQueryService;
  private final StoryMapResponseConverter converter;

  StoryMapQueryController(StoryMapQueryService storyMapQueryService, StoryMapResponseConverter converter) {
    this.storyMapQueryService = storyMapQueryService;
    this.converter = converter;
  }

  @GetMapping("/story-maps")
  List<StoryMapResponse> listStoryMaps(
      @RequestParam String scrumTeamId, @RequestParam String actorEmployeeId) {
    return storyMapQueryService.findMaps(idOf(scrumTeamId), idOf(actorEmployeeId)).stream()
        .map(converter::toStoryMapResponse)
        .toList();
  }

  @GetMapping("/story-maps/{storyMapId}")
  StoryMapTreeResponse getStoryMapTree(
      @PathVariable String storyMapId, @RequestParam String actorEmployeeId) {
    return converter.toTreeResponse(
        storyMapQueryService.getTree(idOf(storyMapId), idOf(actorEmployeeId)));
  }

  @GetMapping("/story-maps/{storyMapId}/versions")
  List<StoryMapResponse> listVersions(
      @PathVariable String storyMapId, @RequestParam String actorEmployeeId) {
    return storyMapQueryService
        .getVersions(idOf(storyMapId), idOf(actorEmployeeId))
        .stream()
        .map(converter::toStoryMapResponse)
        .toList();
  }

  @GetMapping("/story-maps/{storyMapId}/change-histories")
  List<StoryMapChangeHistoryResponse> listChangeHistories(
      @PathVariable String storyMapId, @RequestParam String actorEmployeeId) {
    return storyMapQueryService
        .getChangeHistories(idOf(storyMapId), idOf(actorEmployeeId))
        .stream()
        .map(converter::toChangeHistoryResponse)
        .toList();
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
