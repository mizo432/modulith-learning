package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import undecided.supporting.snowflake.SnowflakeId;

/** リリース管理で対象が存在しない場合の例外（404、RFC 9457）を作る。メッセージの書式をこのクラスに集める。 */
final class NotFoundExceptions {

  private NotFoundExceptions() {}

  /** リリース計画が存在しない場合の例外。 */
  static EntityNotFoundException releasePlan(SnowflakeId releasePlanId) {
    return new EntityNotFoundException("Release plan not found: " + releasePlanId.value());
  }

  /** リリース計画にリリースノートが存在しない場合の例外。 */
  static EntityNotFoundException releaseNoteOf(SnowflakeId releasePlanId) {
    return new EntityNotFoundException(
        "Release note not found: release plan " + releasePlanId.value());
  }

  /** リリース計画に成功指標が存在しない場合の例外。 */
  static EntityNotFoundException successMetricOf(
      SnowflakeId releasePlanId, SnowflakeId successMetricId) {
    return new EntityNotFoundException(
        "Success metric not found: release plan "
            + releasePlanId.value()
            + ", success metric "
            + successMetricId.value());
  }

  /** リリース計画に仮説検証が存在しない場合の例外。 */
  static EntityNotFoundException hypothesisVerificationOf(
      SnowflakeId releasePlanId, SnowflakeId hypothesisVerificationId) {
    return new EntityNotFoundException(
        "Hypothesis verification not found: release plan "
            + releasePlanId.value()
            + ", hypothesis verification "
            + hypothesisVerificationId.value());
  }

  /** リリース計画にフィードバックが存在しない場合の例外。 */
  static EntityNotFoundException feedbackOf(SnowflakeId releasePlanId, SnowflakeId feedbackId) {
    return new EntityNotFoundException(
        "Feedback not found: release plan "
            + releasePlanId.value()
            + ", feedback "
            + feedbackId.value());
  }

  /** デプロイ結果が存在しない場合の例外。 */
  static EntityNotFoundException deployResult(SnowflakeId deployResultId) {
    return new EntityNotFoundException("Deploy result not found: " + deployResultId.value());
  }

  /** スプリントが存在しない（論理削除済みを含む）場合の例外（UC-AD-017 前置条件）。 */
  static EntityNotFoundException sprint(SnowflakeId sprintId) {
    return new EntityNotFoundException("Sprint not found: " + sprintId.value());
  }

  /** スプリントにレトロスペクティブが存在しない場合の例外（UC-AD-018 前置条件）。 */
  static EntityNotFoundException retrospectiveOf(SnowflakeId sprintId) {
    return new EntityNotFoundException("Retrospective not found: sprint " + sprintId.value());
  }

  /** レトロスペクティブが存在しない場合の例外（UC-AD-019 で改善アクションを付けるレトロスペクティブ）。 */
  static EntityNotFoundException retrospective(SnowflakeId retrospectiveId) {
    return new EntityNotFoundException("Retrospective not found: " + retrospectiveId.value());
  }

  /** レトロスペクティブに改善アクションが存在しない場合の例外（UC-AD-020 前置条件）。 */
  static EntityNotFoundException improvementActionOf(
      SnowflakeId retrospectiveId, SnowflakeId improvementActionId) {
    return new EntityNotFoundException(
        "Improvement action not found: retrospective "
            + retrospectiveId.value()
            + ", improvement action "
            + improvementActionId.value());
  }

  /** 利用状況が存在しない場合の例外。 */
  static EntityNotFoundException usage(SnowflakeId usageId) {
    return new EntityNotFoundException("Usage not found: " + usageId.value());
  }
}
