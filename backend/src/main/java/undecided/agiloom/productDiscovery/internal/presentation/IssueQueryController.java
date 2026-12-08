package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.agiloom.productDiscovery.internal.query.IssueQueryService;
import undecided.agiloom.productDiscovery.spi.Issue;
import undecided.agiloom.productDiscovery.spi.IssueStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** 課題の参照系API（UC-DIS-009）。 */
@RestController
@RequestMapping("/api/v1/issues")
public class IssueQueryController {

  private final IssueQueryService issueQueryService;
  private final IssueResponseConverter issueResponseConverter;

  public IssueQueryController(
      IssueQueryService issueQueryService, IssueResponseConverter issueResponseConverter) {
    this.issueQueryService = issueQueryService;
    this.issueResponseConverter = issueResponseConverter;
  }

  /** 課題の一覧を新着順で取得する。状態は任意で、未指定なら絞り込まない。 */
  @GetMapping
  @Transactional(readOnly = true)
  public List<IssueResponse> getIssues(@RequestParam(required = false) IssueStatus status) {
    return issueQueryService.search(status).stream()
        .map(issueResponseConverter::toIssueResponse)
        .toList();
  }

  /** IDを指定して課題の詳細を取得する。 */
  @GetMapping("/{id}")
  @Transactional(readOnly = true)
  public IssueResponse getIssue(@PathVariable String id) {
    Issue issue =
        issueQueryService
            .findById(SnowflakeId.of(Long.parseLong(id)))
            .orElseThrow(() -> new EntityNotFoundException("Issue not found: " + id));
    return issueResponseConverter.toIssueResponse(issue);
  }
}
