package undecided.agiloom.requirementBacklog.internal;

import org.springframework.stereotype.Component;
import undecided.agiloom.requirementBacklog.spi.UndecidedItem;

/**
 * 未決定事項エンティティを UndecidedItemResponse DTO に変換するコンバーターです。
 */
@Component
class UndecidedItemResponseConverter {

  UndecidedItemResponse toUndecidedItemResponse(UndecidedItem item) {
    return UndecidedItemResponse.builder()
        .id(item.getId())
        .scrumTeamId(String.valueOf(item.getScrumTeamId().value()))
        .title(item.getTitle())
        .category(item.getCategory())
        .categoryLabel(item.getCategory().label())
        .details(item.getDetails())
        .status(item.getStatus())
        .statusLabel(item.getStatus().label())
        .decisionContent(item.getDecisionContent())
        .rejectionReason(item.getRejectionReason())
        .creatorEmployeeId(String.valueOf(item.getCreatorEmployeeId().value()))
        .createdAt(item.getCreatedAt())
        .updatedAt(item.getUpdatedAt())
        .build();
  }
}
