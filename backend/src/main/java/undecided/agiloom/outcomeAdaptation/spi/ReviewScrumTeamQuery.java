package undecided.agiloom.outcomeAdaptation.spi;

import java.util.Optional;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Review 参加者の照合（UC-SR-003 制約1・2）と、デモを記録できる開発者の判定（UC-SR-006）に使うスクラムチームの構成を照会するポート。
 *
 * <p>PO/SM・メンバーの正は productDiscovery モジュールにある。本モジュールから直接参照せず、
 * 依存を逆転させて実装は productDiscovery 側に置く。
 */
public interface ReviewScrumTeamQuery {

  /**
   * スクラムチームの構成を返します。
   *
   * @param scrumTeamId スクラムチームの ID
   * @return チームが存在しない場合は空
   */
  Optional<ReviewScrumTeam> findById(SnowflakeId scrumTeamId);
}
