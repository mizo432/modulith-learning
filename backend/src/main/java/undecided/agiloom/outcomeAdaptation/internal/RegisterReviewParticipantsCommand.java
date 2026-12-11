package undecided.agiloom.outcomeAdaptation.internal;

import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.outcomeAdaptation.spi.ReviewParticipantRole;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Review 参加者登録コマンド（UC-SR-003）。
 *
 * @param sprintId 対象 Sprint の ID
 * @param actorEmployeeId 登録を操作した従業員の ID（チームの PO・SM であることを検証する）
 * @param participants 登録する参加者
 */
record RegisterReviewParticipantsCommand(
    SnowflakeId sprintId, SnowflakeId actorEmployeeId, List<Participant> participants) {

  RegisterReviewParticipantsCommand {
    participants = List.copyOf(participants);
  }

  /**
   * 登録する参加者（INF-SR-02）。
   *
   * @param employeeId 選択した従業員の ID（代替フロー2a）。新規に入力した参加者は null（代替フロー2b）
   * @param name 参加者名
   * @param role 役割
   */
  record Participant(@Nullable SnowflakeId employeeId, String name, ReviewParticipantRole role) {}
}
