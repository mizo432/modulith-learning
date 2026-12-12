package undecided.agiloom.outcomeAdaptation.internal;

import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.outcomeAdaptation.spi.ExistingStoryChange;
import undecided.supporting.snowflake.SnowflakeId;

/** 既存の Epic・Feature・Story の変更記録（UC-SR-011）のリポジトリ。 */
interface ExistingStoryChangeRepository extends JpaRepository<ExistingStoryChange, SnowflakeId> {}
