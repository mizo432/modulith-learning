package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterIssueCommandService;
import undecided.agiloom.productDiscovery.internal.command.UpdateIssueCommand;
import undecided.agiloom.productDiscovery.internal.command.UpdateIssueCommandService;
import undecided.agiloom.productDiscovery.internal.query.IssueQueryService;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.supporting.snowflake.SnowflakeId;

/** 課題のコマンド系API（UC-DIS-007 登録、UC-DIS-008 更新）。 */
@RestController
@RequestMapping("/api/v1/issues")
public class IssueCommandController {

  private final RegisterIssueCommandService registerIssueCommandService;
  private final UpdateIssueCommandService updateIssueCommandService;
  private final IssueQueryService issueQueryService;
  private final IssueResponseConverter issueResponseConverter;

  public IssueCommandController(
      RegisterIssueCommandService registerIssueCommandService,
      UpdateIssueCommandService updateIssueCommandService,
      IssueQueryService issueQueryService,
      IssueResponseConverter issueResponseConverter) {
    this.registerIssueCommandService = registerIssueCommandService;
    this.updateIssueCommandService = updateIssueCommandService;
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

  @PutMapping("/{issueId}")
  public ResponseEntity<IssueResponse> updateIssue(
      @PathVariable String issueId, @Valid @RequestBody UpdateIssueRequest request) {
    // String→SnowflakeId の変換器は登録されていないため、文字列で受けて変換する（ProductGoalCommandController と同じ）
    UpdateIssueCommand command =
        UpdateIssueCommand.builder()
            .issueId(SnowflakeId.of(Long.parseLong(issueId)))
            .title(request.getTitle())
            .background(request.getBackground())
            .impact(request.getImpact())
            .status(request.getStatus())
            .build();

    SnowflakeId id = updateIssueCommandService.execute(command);
    Issue issue = issueQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(issueResponseConverter.toIssueResponse(issue));
  }
}
