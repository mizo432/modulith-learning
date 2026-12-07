package undecided.agiloom.productDiscovery.internal.presentation;

import org.springframework.stereotype.Component;
import undecided.agiloom.productDiscovery.spi.Issue;

/** IssueエンティティをResponse DTOに変換するコンバーターです。 */
@Component
public class IssueResponseConverter {

  public IssueResponse toIssueResponse(Issue issue) {
    return IssueResponse.builder()
        .id(issue.getId())
        .title(issue.getTitle())
        .background(issue.getBackground())
        .impact(issue.getImpact())
        .reporter(issue.getReporter())
        .status(issue.getStatus())
        .createdAt(issue.getCreatedAt())
        .updatedAt(issue.getUpdatedAt())
        .build();
  }
}
