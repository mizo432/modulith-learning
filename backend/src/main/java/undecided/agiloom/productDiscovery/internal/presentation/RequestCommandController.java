package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.command.RegisterRequestCommand;
import undecided.agiloom.productDiscovery.internal.command.RegisterRequestCommandService;
import undecided.agiloom.productDiscovery.internal.query.RequestQueryService;
import undecided.agiloom.productDiscovery.spi.Request;
import undecided.supporting.snowflake.SnowflakeId;

/** 要望のコマンド系API（UC-DIS-013）。 */
@RestController
@RequestMapping("/api/v1/requests")
public class RequestCommandController {

  private final RegisterRequestCommandService registerRequestCommandService;
  private final RequestQueryService requestQueryService;
  private final RequestResponseConverter requestResponseConverter;

  public RequestCommandController(
      RegisterRequestCommandService registerRequestCommandService,
      RequestQueryService requestQueryService,
      RequestResponseConverter requestResponseConverter) {
    this.registerRequestCommandService = registerRequestCommandService;
    this.requestQueryService = requestQueryService;
    this.requestResponseConverter = requestResponseConverter;
  }

  @PostMapping
  public ResponseEntity<RequestResponse> registerRequest(
      @Valid @RequestBody RegisterRequestRequest request) {
    RegisterRequestCommand command =
        RegisterRequestCommand.builder()
            .issueId(request.getIssueId())
            .title(request.getTitle())
            .content(request.getContent())
            .submitter(request.getSubmitter())
            .build();

    SnowflakeId id = registerRequestCommandService.execute(command);
    Request registered = requestQueryService.findById(id).orElseThrow();
    return ResponseEntity.ok(requestResponseConverter.toRequestResponse(registered));
  }
}
