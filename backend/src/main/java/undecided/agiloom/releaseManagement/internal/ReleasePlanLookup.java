package undecided.agiloom.releaseManagement.internal;

import jakarta.persistence.EntityNotFoundException;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 操作の対象となるリリース計画を取得する。存在しなければ 404（RFC 9457）にする例外を投げる。
 *
 * <p>リポジトリのテストダブルでも同じ判定になるよう、リポジトリの default メソッドにせず {@code findById} を呼ぶ。
 */
final class ReleasePlanLookup {

  private ReleasePlanLookup() {}

  /**
   * @throws EntityNotFoundException リリース計画が存在しない場合
   */
  static ReleasePlan getExisting(ReleasePlanRepository repository, SnowflakeId releasePlanId) {
    return repository
        .findById(releasePlanId)
        .orElseThrow(() -> NotFoundExceptions.releasePlan(releasePlanId));
  }
}
