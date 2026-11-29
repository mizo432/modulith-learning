package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssue;
import undecided.supporting.snowflake.SnowflakeId;

@RestController
class RegisteredIssueQueryController {

  private final RegisteredIssueQueryService registeredIssueQueryService;
  private final RegisteredIssueResponseConverter registeredIssueResponseConverter;

  RegisteredIssueQueryController(
      RegisteredIssueQueryService registeredIssueQueryService,
      RegisteredIssueResponseConverter registeredIssueResponseConverter) {
    this.registeredIssueQueryService = registeredIssueQueryService;
    this.registeredIssueResponseConverter = registeredIssueResponseConverter;
  }

  @GetMapping("/api/v1/registered-issues")
  @Transactional(readOnly = true)
  List<RegisteredIssueResponse> getRegisteredIssues(@RequestParam String scrumTeamId) {
    SnowflakeId teamId = SnowflakeId.of(Long.parseLong(scrumTeamId));
    List<RegisteredIssue> issues = registeredIssueQueryService.findByScrumTeamId(teamId);
    return issues.stream()
        .map(registeredIssueResponseConverter::toRegisteredIssueResponse)
        .toList();
  }

  @GetMapping("/api/v1/registered-issues/{id}")
  @Transactional(readOnly = true)
  RegisteredIssueResponse getRegisteredIssue(@PathVariable String id) {
    SnowflakeId registeredIssueId = SnowflakeId.of(Long.parseLong(id));
    RegisteredIssue issue =
        registeredIssueQueryService
            .findById(registeredIssueId)
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Registered issue not found: " + registeredIssueId));
    return registeredIssueResponseConverter.toRegisteredIssueResponse(issue);
  }
}
