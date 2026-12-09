package undecided.agiloom.sprintExecution.internal.presentation;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.sprintExecution.internal.query.ImpedimentQueryService;
import undecided.supporting.snowflake.SnowflakeId;

/** 障害の参照系API（UC-SP-011 障害を参照する）。 */
@RestController
public class ImpedimentQueryController {

  private final ImpedimentQueryService impedimentQueryService;

  public ImpedimentQueryController(ImpedimentQueryService impedimentQueryService) {
    this.impedimentQueryService = impedimentQueryService;
  }

  /** スプリントの障害一覧を登録順で返す。 */
  @GetMapping("/api/v1/sprints/{sprintId}/impediments")
  public ResponseEntity<List<ImpedimentResponse>> listImpediments(@PathVariable String sprintId) {
    // String→SnowflakeId の変換器は登録されていないため、文字列で受けて変換する（数値でなければ 400）
    List<ImpedimentResponse> body =
        impedimentQueryService.findAllBySprintId(idOf(sprintId)).stream()
            .map(ImpedimentResponse::from)
            .toList();
    return ResponseEntity.ok(body);
  }

  /** 障害の詳細を返す。 */
  @GetMapping("/api/v1/sprints/{sprintId}/impediments/{impedimentId}")
  public ResponseEntity<ImpedimentResponse> getImpediment(
      @PathVariable String sprintId, @PathVariable String impedimentId) {
    SnowflakeId sprint = idOf(sprintId);
    SnowflakeId impediment = idOf(impedimentId);
    return ResponseEntity.ok(
        ImpedimentResponse.from(impedimentQueryService.getBySprintIdAndId(sprint, impediment)));
  }

  private static SnowflakeId idOf(String value) {
    return SnowflakeId.of(Long.parseLong(value));
  }
}
