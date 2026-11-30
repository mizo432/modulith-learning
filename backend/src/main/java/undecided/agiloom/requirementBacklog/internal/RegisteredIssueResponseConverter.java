package undecided.agiloom.requirementBacklog.internal;

import org.springframework.stereotype.Component;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssue;

/**
 * 課題エンティティを RegisteredIssueResponse DTO に変換するコンバーターです。
 */
@Component
class RegisteredIssueResponseConverter {

  RegisteredIssueResponse toRegisteredIssueResponse(RegisteredIssue issue) {
    return RegisteredIssueResponse.builder()
        .id(issue.getId())
        .scrumTeamId(String.valueOf(issue.getScrumTeamId().value()))
        .title(issue.getTitle())
        .details(issue.getDetails())
        .impact(issue.getImpact())
        .background(issue.getBackground())
        .status(issue.getStatus().name())
        .urgency(issue.getUrgency() != null ? issue.getUrgency().name() : null)
        .registrantEmployeeId(String.valueOf(issue.getRegistrantEmployeeId().value()))
        .createdAt(issue.getCreatedAt())
        .updatedAt(issue.getUpdatedAt())
        .build();
  }
}
