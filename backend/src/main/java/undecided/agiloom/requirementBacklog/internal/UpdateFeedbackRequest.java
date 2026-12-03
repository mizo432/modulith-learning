package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import undecided.agiloom.requirementBacklog.spi.FeedbackCategory;
import undecided.agiloom.requirementBacklog.spi.FeedbackStatus;

/**
 * フィードバック更新リクエスト（UC-BL-005）。
 *
 * <p>対応状況は必須です。判断理由は任意で、1000文字以内です（長さはサービスで検証します）。
 */
@Data
class UpdateFeedbackRequest {

  @NotBlank private String actorEmployeeId;

  @NotNull private FeedbackStatus status;

  private String handlingReason;

  private FeedbackCategory category;
}
