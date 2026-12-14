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

  /** デプロイ結果が存在しない場合の例外。 */
  static EntityNotFoundException deployResult(SnowflakeId deployResultId) {
    return new EntityNotFoundException("Deploy result not found: " + deployResultId.value());
  }

  /** 利用状況が存在しない場合の例外。 */
  static EntityNotFoundException usage(SnowflakeId usageId) {
    return new EntityNotFoundException("Usage not found: " + usageId.value());
  }
}
