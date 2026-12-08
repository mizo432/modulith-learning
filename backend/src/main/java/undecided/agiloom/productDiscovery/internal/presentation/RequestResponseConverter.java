package undecided.agiloom.productDiscovery.internal.presentation;

import org.springframework.stereotype.Component;
import undecided.agiloom.productDiscovery.spi.Request;

/** RequestエンティティをResponse DTOに変換するコンバーターです。 */
@Component
public class RequestResponseConverter {

  public RequestResponse toRequestResponse(Request request) {
    return RequestResponse.builder()
        .id(request.getId())
        .issueId(request.getIssueId())
        .title(request.getTitle())
        .content(request.getContent())
        .submitter(request.getSubmitter())
        .status(request.getStatus())
        .createdAt(request.getCreatedAt())
        .updatedAt(request.getUpdatedAt())
        .build();
  }
}
