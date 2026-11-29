package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.UndecidedItem;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 未決定事項クエリサービス（UC-BL-035）。
 */
@Service
@Transactional(readOnly = true)
class UndecidedItemQueryService {

  private final UndecidedItemRepository undecidedItemRepository;

  UndecidedItemQueryService(@NonNull UndecidedItemRepository undecidedItemRepository) {
    this.undecidedItemRepository = undecidedItemRepository;
  }

  /**
   * チームの未決定事項一覧を取得します。
   *
   * @param scrumTeamId スクラムチームID
   * @return 未決定事項一覧（作成日時の降順）
   */
  public List<UndecidedItem> findByScrumTeamId(@NonNull SnowflakeId scrumTeamId) {
    return undecidedItemRepository.findByScrumTeamId(scrumTeamId);
  }

  /**
   * 未決定事項の詳細を取得します。
   *
   * @param undecidedItemId 未決定事項ID
   * @return 未決定事項（存在する場合）
   */
  public Optional<UndecidedItem> findById(@NonNull SnowflakeId undecidedItemId) {
    return undecidedItemRepository.findById(undecidedItemId);
  }
}
