package undecided.agiloom.requirementBacklog.internal;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.requirementBacklog.spi.SourceControlRepositorySetting;
import undecided.supporting.snowflake.SnowflakeId;

/** ソース管理リポジトリ設定のリポジトリ（UC-BL-025、Issue #1131）。 */
interface SourceControlRepositorySettingRepository
    extends JpaRepository<SourceControlRepositorySetting, SnowflakeId> {

  Optional<SourceControlRepositorySetting> findByScrumTeamId(SnowflakeId scrumTeamId);
}
