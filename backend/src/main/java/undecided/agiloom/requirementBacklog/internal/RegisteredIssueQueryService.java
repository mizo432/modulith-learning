package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.RegisteredIssue;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 課題クエリサービス（UC-BL-001 の参照基盤）。
 */
@Service
@Transactional(readOnly = true)
class RegisteredIssueQueryService {

  private final RegisteredIssueRepository registeredIssueRepository;

  RegisteredIssueQueryService(@NonNull RegisteredIssueRepository registeredIssueRepository) {
    this.registeredIssueRepository = registeredIssueRepository;
  }

  /**
   * チームの課題一覧を取得します。
   *
   * @param scrumTeamId スクラムチームID
   * @return 課題一覧（作成日時の降順）
   */
  public List<RegisteredIssue> findByScrumTeamId(@NonNull SnowflakeId scrumTeamId) {
    return registeredIssueRepository.findByScrumTeamId(scrumTeamId);
  }

  /**
   * 課題の詳細を取得します。
   *
   * @param registeredIssueId 課題ID
   * @return 課題（存在する場合）
   */
  public Optional<RegisteredIssue> findById(@NonNull SnowflakeId registeredIssueId) {
    return registeredIssueRepository.findById(registeredIssueId);
  }
}
