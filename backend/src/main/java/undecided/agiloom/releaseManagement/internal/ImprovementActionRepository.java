package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション（INF-AD-09）のリポジトリ。同時の操作による DB の違反（記録の一意制約違反、更新の楽観ロックの失敗）をサービスの
 * 中で検出するため、{@code saveAndFlush} を持つ {@link JpaRepository} を継承する。各メソッドの用途はメソッドの Javadoc に書く。
 */
interface ImprovementActionRepository extends JpaRepository<ImprovementAction, SnowflakeId> {

  /**
   * レトロスペクティブに、アクション名・担当者・期限が同じ改善アクションがあるかを返す（INF-AD-09 同一性、
   * docs/plans/issue-792-plan.md R7）。
   */
  boolean existsByRetrospectiveIdAndNameAndAssigneeAndDueDate(
      SnowflakeId retrospectiveId, String name, String assignee, LocalDate dueDate);

  /**
   * レトロスペクティブに属する改善アクションを ID で返す（UC-AD-020 前置条件）。別のレトロスペクティブの改善アクションは返さない。
   */
  Optional<ImprovementAction> findByIdAndRetrospectiveId(SnowflakeId id, SnowflakeId retrospectiveId);
}
