package undecided.agiloom.releaseManagement.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.releaseManagement.spi.Feedback;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * フィードバック（INF-AD-07）のリポジトリ。requirementBacklog の FeedbackRepository と Bean 名が衝突しないよう、
 * ReleaseFeedback で始まる名前にする（docs/plans/issue-788-plan.md F6）。
 */
interface ReleaseFeedbackRepository extends JpaRepository<Feedback, SnowflakeId> {}
