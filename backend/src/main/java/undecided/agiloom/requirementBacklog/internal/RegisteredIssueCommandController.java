package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssue;
import undecided.supporting.snowflake.SnowflakeId;

@RestController
class RegisteredIssueCommandController {

  private final CreateRegisteredIssueCommandService createRegisteredIssueCommandService;
  private final RegisteredIssueQueryService registeredIssueQueryService;
  private final RegisteredIssueResponseConverter registeredIssueResponseConverter;

  RegisteredIssueCommandController(
      CreateRegisteredIssueCommandService createRegisteredIssueCommandService,
      RegisteredIssueQueryService registeredIssueQueryService,
      RegisteredIssueResponseConverter registeredIssueResponseConverter) {
    this.createRegisteredIssueCommandService = createRegisteredIssueCommandService;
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
            .actorEmployeeId(SnowflakeId.of(Long.parseLong(request.getActorEmployeeId())))
            .build();

    SnowflakeId id = createRegisteredIssueCommandService.execute(command);
    RegisteredIssue issue = registeredIssueQueryService.findById(id).orElseThrow();
    return ResponseEntity.status(201)
        .body(registeredIssueResponseConverter.toRegisteredIssueResponse(issue));
  }
}
