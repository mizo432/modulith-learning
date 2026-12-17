package undecided.agiloom.productDiscovery.internal;

import java.util.function.Predicate;
import undecided.agiloom.productDiscovery.spi.ScrumTeam;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * プロダクトのスクラムチームから従業員の役割を判定する。他モジュールのポート（役割の判定）の実装が共通に使い、プロダクトの存在と
 * チームの読み出し方をここに集める。どの役割をどう判定するかは、条件を渡す呼び出し側に書く。ただし、複数のポートが同じ意味で使う
 * 開発者の定義だけは {@link #isDeveloper} に置く。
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

  /**
   * 未削除のプロダクトに属するチームが条件を満たすかを返す。チームが存在しない、またはチームのプロダクトが論理削除済みの場合は
   * false。プロダクトの削除状態は {@link #anyTeamMatches} と同じくリポジトリから読む。
   */
  boolean teamMatches(SnowflakeId scrumTeamId, Predicate<ScrumTeam> condition) {
    return scrumTeamRepository
        .findById(scrumTeamId)
        .filter(
            team ->
                productRepository.findByIdAndDeletedAtIsNull(team.getProduct().getId()).isPresent())
        .map(condition::test)
        .orElse(false);
  }

  /**
   * 開発者は、メンバーに含まれ PO でも SM でもない従業員とする（UC-SR-006 の開発者と同じ定義）。SM（ACT-03）は開発者を求める操作
   * （UC-AD-001、UC-PR-006、UC-PR-007 など）のアクターでないため、メンバーとして登録されていても開発者とみなさない。
   */
  static boolean isDeveloper(ScrumTeam team, SnowflakeId employeeId) {
    return team.hasMember(employeeId)
        && !team.isProductOwner(employeeId)
        && !team.isScrumMaster(employeeId);
  }
}
