package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.Usage;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 利用状況（INF-AD-04）の参照サービス。利用状況確認 API が登録した内容を読み直して応答にするためと、利用者が登録内容を確認する
 * （UC-AD-009 基本フロー5）ために使う。参照では ES-07 に問い合わせず、登録済みの内容をそのまま返す。
 */
@Service
@Transactional(readOnly = true)
class UsageQueryService {

  private final UsageRepository usageRepository;

  UsageQueryService(UsageRepository usageRepository) {
    this.usageRepository = usageRepository;
  }

  /** ID で利用状況を返す。 */
  Optional<Usage> findById(SnowflakeId id) {
    return usageRepository.findById(id);
  }

  /** 利用状況の一覧を、作成日時の降順・同じ時刻なら ID の降順で返す。 */
  List<Usage> findAll() {
    return usageRepository.findAllByOrderByCreatedAtDescIdDesc();
  }

  /**
   * ID で利用状況を返す。
   *
   * @throws jakarta.persistence.EntityNotFoundException 利用状況が存在しない場合
   */
  Usage getById(SnowflakeId id) {
    return usageRepository.findById(id).orElseThrow(() -> NotFoundExceptions.usage(id));
  }
}
