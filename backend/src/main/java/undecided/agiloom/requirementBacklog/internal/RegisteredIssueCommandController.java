package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.Valid;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssue;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssueStatus;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssueUrgency;
import undecided.supporting.snowflake.SnowflakeId;

@RestController
class RegisteredIssueCommandController {

  private final CreateRegisteredIssueCommandService createRegisteredIssueCommandService;
  private final UpdateRegisteredIssueCommandService updateRegisteredIssueCommandService;
  private final RegisteredIssueQueryService registeredIssueQueryService;
  private final RegisteredIssueResponseConverter registeredIssueResponseConverter;

  RegisteredIssueCommandController(
      CreateRegisteredIssueCommandService createRegisteredIssueCommandService,
      UpdateRegisteredIssueCommandService updateRegisteredIssueCommandService,
      RegisteredIssueQueryService registeredIssueQueryService,
      RegisteredIssueResponseConverter registeredIssueResponseConverter) {
    this.createRegisteredIssueCommandService = createRegisteredIssueCommandService;
    this.updateRegisteredIssueCommandService = updateRegisteredIssueCommandService;
    this.registeredIssueQueryService = registeredIssueQueryService;
    this.registeredIssueResponseConverter = registeredIssueResponseConverter;
  }

  @PostMapping("/api/v1/registered-issues")
  ResponseEntity<RegisteredIssueResponse> createRegisteredIssue(
      @Valid @RequestBody CreateRegisteredIssueRequest request) {
    CreateRegisteredIssueCommand command =
        CreateRegisteredIssueCommand.builder()
            .scrumTeamId(SnowflakeId.of(Long.parseLong(request.getScrumTeamId())))
            .title(request.getTitle())
            .details(request.getDetails())
            .impact(request.getImpact())
            .background(request.getBackground())
            .urgency(parseUrgency(request.getUrgency()))
            .actorEmployeeId(SnowflakeId.of(Long.parseLong(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = createRegisteredIssueCommandService.execute(command);
    RegisteredIssue issue = registeredIssueQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(201)
        .body(registeredIssueResponseConverter.toRegisteredIssueResponse(issue));
  }

  @PutMapping("/api/v1/registered-issues/{registeredIssueId}")
  ResponseEntity<RegisteredIssueResponse> updateRegisteredIssue(
      @PathVariable String registeredIssueId, @Valid @RequestBody UpdateRegisteredIssueRequest request) {
    UpdateRegisteredIssueCommand command =
        UpdateRegisteredIssueCommand.builder()
            .issueId(SnowflakeId.of(Long.parseLong(registeredIssueId)))
            .title(request.getTitle())
            .details(request.getDetails())
            .impact(request.getImpact())
            .background(request.getBackground())
            .status(RegisteredIssueStatus.valueOf(request.getStatus()))
            .urgency(parseUrgency(request.getUrgency()))
            .actorEmployeeId(SnowflakeId.of(Long.parseLong(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = updateRegisteredIssueCommandService.execute(command);
    RegisteredIssue issue = registeredIssueQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(registeredIssueResponseConverter.toRegisteredIssueResponse(issue));
  }

  private static @Nullable RegisteredIssueUrgency parseUrgency(@Nullable String urgency) {
    if (urgency == null || urgency.isBlank()) {
      return null;
    }
    return RegisteredIssueUrgency.valueOf(urgency);
  }
}
