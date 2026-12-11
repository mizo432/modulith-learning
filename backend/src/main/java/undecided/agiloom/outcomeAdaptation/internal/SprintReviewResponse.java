package undecided.agiloom.outcomeAdaptation.internal;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.DemoOutcome;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgenda;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAgendaType;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipant;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRole;
import undecided.agiloom.outcomeAdaptation.spi.SprintReview;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewDemoTarget;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewIncompleteItem;
import undecided.agiloom.outcomeAdaptation.spi.SprintReviewStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Sprint Review のレスポンス。ID は JavaScript の Number 精度対策のため文字列で返す。
 *
 * @param id Sprint Review の ID
 * @param sprintId 対象 Sprint の ID
 * @param reviewDate 開催日
 * @param status 状態（コード値）
 * @param createdAt 作成日時
 * @param updatedAt 更新日時
 * @param summary 成果（未準備・未指定なら null、UC-SR-002）
 * @param demoTargets デモ対象インクリメント（UC-SR-002）とデモの記録（UC-SR-006）
 * @param incompleteItems 未完了の Sprint Backlog 項目とその理由（UC-SR-002 代替フロー4a）
 * @param agendaItems Review議題（順序の昇順、未設定なら空、UC-SR-004）
 * @param participants Review 参加者（UC-SR-003）
 */
record SprintReviewResponse(
    String id,
    String sprintId,
    LocalDate reviewDate,
    SprintReviewStatus status,
    LocalDateTime createdAt,
    LocalDateTime updatedAt,
    @Nullable String summary,
    List<DemoTargetResponse> demoTargets,
    List<IncompleteItemResponse> incompleteItems,
    List<AgendaItemResponse> agendaItems,
    List<ParticipantResponse> participants) {

  static SprintReviewResponse from(SprintReview review) {
    return new SprintReviewResponse(
        idString(review.getId()),
        idString(review.getSprintId()),
        review.getReviewDate(),
        review.getStatus(),
        review.getCreatedAt(),
        review.getUpdatedAt(),
        review.getSummary(),
        review.getDemoTargets().stream().map(DemoTargetResponse::from).toList(),
        review.getIncompleteItems().stream().map(IncompleteItemResponse::from).toList(),
        review.getAgendaItems().stream().map(AgendaItemResponse::from).toList(),
        review.getParticipants().stream().map(ParticipantResponse::from).toList());
  }

  /** ID を応答用の文字列にする（JavaScript の Number 精度対策）。 */
  static String idString(SnowflakeId id) {
    return Objects.requireNonNull(id.value()).toString();
  }

  /**
   * デモ対象インクリメント（INF-SR-04）。デモしていなければ成否・実施結果・失敗の理由・実施日時は null。
   *
   * @param id デモ対象の ID
   * @param incrementName インクリメント名
   * @param description 説明
   * @param sprintBacklogItemId デモ対象の Sprint Backlog 項目の ID
   * @param outcome デモの成否（コード値、UC-SR-006）
   * @param result デモの実施結果
   * @param failureReason デモの失敗の理由
   * @param demonstratedAt デモの実施日時
   */
  record DemoTargetResponse(
      String id,
      String incrementName,
      @Nullable String description,
      String sprintBacklogItemId,
      @Nullable DemoOutcome outcome,
      @Nullable String result,
      @Nullable String failureReason,
      @Nullable LocalDateTime demonstratedAt) {

    static DemoTargetResponse from(SprintReviewDemoTarget target) {
      return new DemoTargetResponse(
          idString(target.getId()),
          target.getIncrementName(),
          target.getDescription(),
          idString(target.getSprintBacklogItemId()),
          target.getDemoOutcome(),
          target.getDemoResult(),
          target.getFailureReason(),
          target.getDemonstratedAt());
    }
  }

  /**
   * 未完了の Sprint Backlog 項目とその理由。
   *
   * @param id 未完了項目の ID
   * @param sprintBacklogItemId Sprint Backlog 項目の ID
   * @param reason 未完了の理由
   */
  record IncompleteItemResponse(String id, String sprintBacklogItemId, String reason) {

    static IncompleteItemResponse from(SprintReviewIncompleteItem item) {
      return new IncompleteItemResponse(
          idString(item.getId()), idString(item.getSprintBacklogItemId()), item.getReason());
    }
  }

  /**
   * Review議題（INF-SR-03）。
   *
   * @param id 議題の ID
   * @param agendaType 区分（コード値）
   * @param title 議題名
   * @param displayOrder 順序（1 から）
   * @param description 説明
   * @param createdAt 作成日時
   */
  record AgendaItemResponse(
      String id,
      ReviewAgendaType agendaType,
      String title,
      int displayOrder,
      @Nullable String description,
      LocalDateTime createdAt) {

    static AgendaItemResponse from(ReviewAgenda agenda) {
      return new AgendaItemResponse(
          idString(agenda.getId()),
          agenda.getAgendaType(),
          agenda.getTitle(),
          agenda.getDisplayOrder(),
          agenda.getDescription(),
          agenda.getCreatedAt());
    }
  }

  /**
   * Review 参加者。
   *
   * @param id 参加者の ID
   * @param employeeId 選択した従業員の ID（新規に入力した参加者は null）
   * @param name 参加者名
   * @param role 役割（コード値）
   * @param registeredAt 登録日時
   */
  record ParticipantResponse(
      String id,
      @Nullable String employeeId,
      String name,
      ReviewParticipantRole role,
      LocalDateTime registeredAt) {

    static ParticipantResponse from(ReviewParticipant participant) {
      SnowflakeId employeeId = participant.employeeId();
      return new ParticipantResponse(
          idString(participant.id()),
          employeeId == null ? null : idString(employeeId),
          participant.name(),
          participant.role(),
          participant.registeredAt());
    }
  }
}
