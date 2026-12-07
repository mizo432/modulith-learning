package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.query.IssueQueryService;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.supporting.snowflake.SnowflakeId;

/** 課題のコマンド系API（UC-DIS-007）。 */
@RestController
@RequestMapping("/api/v1/issues")
public class IssueCommandController {

  private final RegisterIssueCommandService registerIssueCommandService;
  private final IssueQueryService issueQueryService;
  private final IssueResponseConverter issueResponseConverter;

  public IssueCommandController(
      RegisterIssueCommandService registerIssueCommandService,
      IssueQueryService issueQueryService,
      IssueResponseConverter issueResponseConverter) {
    this.registerIssueCommandService = registerIssueCommandService;
    this.issueQueryService = issueQueryService;
    this.issueResponseConverter = issueResponseConverter;
  }

  @PostMapping
  public ResponseEntity<IssueResponse> registerIssue(
      @Valid @RequestBody RegisterIssueRequest request) {
    RegisterIssueCommand command =
        RegisterIssueCommand.builder()
            .title(request.getTitle())
            .background(request.getBackground())
            .impact(request.getImpact())
            .reporter(request.getReporter())
            .build();

    SnowflakeId id = registerIssueCommandService.execute(command);
    Issue issue = issueQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(issueResponseConverter.toIssueResponse(issue));
  }
}
