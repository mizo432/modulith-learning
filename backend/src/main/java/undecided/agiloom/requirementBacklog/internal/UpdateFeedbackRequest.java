package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.FeedbackCategory;
import undecided.agiloom.requirementBacklog.spi.FeedbackStatus;

/**
 * フィードバック更新リクエスト（UC-BL-005）。
 *
 * <p>対応状況は必須です。判断理由は任意で、1000文字以内です（長さはサービスで検証します）。
 */
// Jackson が setter 経由で値を設定するため、生成直後の未初期化を静的には検証できない
@SuppressWarnings("NullAway")
@Data
class UpdateFeedbackRequest {

  @NotBlank private String actorEmployeeId;

  @NotNull private FeedbackStatus status;

  @Nullable private String handlingReason;

  @Nullable private FeedbackCategory category;
}
