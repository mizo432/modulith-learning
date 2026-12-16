package undecided.agiloom.productDiscovery.internal;

import java.util.function.Predicate;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * プロダクトのスクラムチームから従業員の役割を判定する。他モジュールのポート（役割の判定）の実装が共通に使い、プロダクトの存在と
 * チームの読み出し方をここに集める。どの役割をどう判定するかは、条件を渡す呼び出し側に書く。
 */
final class ProductTeamRoles {

  private final ProductRepository productRepository;
  private final ScrumTeamRepository scrumTeamRepository;

  ProductTeamRoles(ProductRepository productRepository, ScrumTeamRepository scrumTeamRepository) {
    this.productRepository = productRepository;
    this.scrumTeamRepository = scrumTeamRepository;
  }

  /**
   * 未削除のプロダクトのいずれかのチームが条件を満たすかを返す。プロダクトが存在しない（論理削除済みを含む）、またはチームがない場合は
   * false。
   */
  boolean anyTeamMatches(SnowflakeId productId, Predicate<ScrumTeam> condition) {
    if (productRepository.findByIdAndDeletedAtIsNull(productId).isEmpty()) {
      return false;
    }
    return scrumTeamRepository.findByProductId(productId).stream().anyMatch(condition);
  }
}
