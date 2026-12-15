package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.releaseManagement.spi.Feedback;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック（INF-AD-07）のリポジトリ。requirementBacklog の FeedbackRepository と Bean 名が衝突しないよう、
 * ReleaseFeedback で始まる名前にする（docs/plans/issue-788-plan.md F6）。各メソッドの用途はメソッドの Javadoc に書く。
 */
interface ReleaseFeedbackRepository extends JpaRepository<Feedback, SnowflakeId> {

  /** リリース計画に属するフィードバックを ID で返す。計画の下のパスで指定されたフィードバックを特定するため、別の計画に属するフィードバックは返さない。 */
  Optional<Feedback> findByIdAndReleasePlanId(SnowflakeId id, SnowflakeId releasePlanId);

  /** 一覧の参照（UC-AD-016）。作成日時の降順、同じ時刻なら ID の降順で、毎回同じ順に返す。 */
  List<Feedback> findAllByOrderByCreatedAtDescIdDesc();
}
