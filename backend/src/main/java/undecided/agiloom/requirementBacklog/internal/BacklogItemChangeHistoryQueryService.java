package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItemChangeHistory;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * バックログ項目の変更履歴の参照サービス（UC-BL-020）。
 */
@Service
@Transactional(readOnly = true)
class BacklogItemChangeHistoryQueryService {

  private final BacklogItemChangeHistoryRepository changeHistoryRepository;

  BacklogItemChangeHistoryQueryService(
      @NonNull BacklogItemChangeHistoryRepository changeHistoryRepository) {
    this.changeHistoryRepository = changeHistoryRepository;
  }

  List<BacklogItemChangeHistory> findByBacklogItemId(@NonNull SnowflakeId backlogItemId) {
    return changeHistoryRepository.findByBacklogItemId(backlogItemId);
  }
}
