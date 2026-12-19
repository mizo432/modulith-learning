package undecided.agiloom.qualityVerification.internal;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDone;

/** Definition of Done（INF-QL-01）のコマンド API。各操作の UC はメソッドの Javadoc に書く。 */
@RestController
class DefinitionOfDoneCommandController {

  private final DefineDefinitionOfDoneCommandService defineDefinitionOfDoneCommandService;

  DefinitionOfDoneCommandController(
      DefineDefinitionOfDoneCommandService defineDefinitionOfDoneCommandService) {
    this.defineDefinitionOfDoneCommandService = defineDefinitionOfDoneCommandService;
  }

  /**
   * スクラムチームに Definition of Done を定義し、201 で定義した DoD を返す（UC-QL-001）。DoD はチームごとに 1 つのため、チームの下の
   * パスにする。
   */
  @PostMapping("/api/v1/scrum-teams/{scrumTeamId}/definition-of-done")
  public ResponseEntity<DefinitionOfDoneResponse> defineDefinitionOfDone(
      @PathVariable String scrumTeamId,
      @Valid @RequestBody DefineDefinitionOfDoneRequest request) {
    DefinitionOfDone defined =
        defineDefinitionOfDoneCommandService.execute(
            request.toCommand(RequestIds.of(scrumTeamId)));
    return ResponseEntity.status(HttpStatus.CREATED).body(DefinitionOfDoneResponse.from(defined));
  }
}
