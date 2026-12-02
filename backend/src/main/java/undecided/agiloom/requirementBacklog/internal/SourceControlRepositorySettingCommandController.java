package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import undecided.supporting.snowflake.SnowflakeId;

/** ソース管理リポジトリ設定を保存するコマンドコントローラ（UC-BL-025、Issue #1131）。 */
@RestController
class SourceControlRepositorySettingCommandController {

  private final SaveSourceControlRepositorySettingCommandService commandService;

  SourceControlRepositorySettingCommandController(
      SaveSourceControlRepositorySettingCommandService commandService) {
    this.commandService = commandService;
  }

  @PutMapping("/api/v1/scrum-teams/{scrumTeamId}/source-control-repository-setting")
  ResponseEntity<SourceControlRepositorySettingResponse> saveSetting(
      @PathVariable String scrumTeamId,
      @RequestBody @Valid SaveSourceControlRepositorySettingRequest request) {
    SaveSourceControlRepositorySettingCommand command =
        SaveSourceControlRepositorySettingCommand.builder()
            .scrumTeamId(idOf(scrumTeamId))
            .owner(request.getOwner())
            .repository(request.getRepository())
            .accessToken(request.getAccessToken())
            .actorEmployeeId(idOf(request.getActorEmployeeId()))
            .build();
    return ResponseEntity.ok(commandService.execute(command));
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
