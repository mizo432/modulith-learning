package undecided.agiloom.releaseManagement.internal;

import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション（INF-AD-09）のリポジトリ。同時の記録による一意制約違反をサービスの中で検出するため、{@code saveAndFlush} を持つ
 * {@link JpaRepository} を継承する。各メソッドの用途はメソッドの Javadoc に書く。
 */
interface ImprovementActionRepository extends JpaRepository<ImprovementAction, SnowflakeId> {

  /**
   * レトロスペクティブに、アクション名・担当者・期限が同じ改善アクションがあるかを返す（INF-AD-09 同一性、
   * docs/plans/issue-792-plan.md R7）。
   */
  boolean existsByRetrospectiveIdAndNameAndAssigneeAndDueDate(
      SnowflakeId retrospectiveId, String name, String assignee, LocalDate dueDate);
}
