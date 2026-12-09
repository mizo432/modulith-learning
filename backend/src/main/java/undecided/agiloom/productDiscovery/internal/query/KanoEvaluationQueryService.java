package undecided.agiloom.productDiscovery.internal.query;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.KanoEvaluationRepository;
import undecided.agiloom.productDiscovery.spi.KanoClassification;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.supporting.snowflake.SnowflakeId;

/** Kano評価結果参照クエリサービス（UC-DIS-024）。 */
@Service
@Transactional(readOnly = true)
public class KanoEvaluationQueryService {

  /** 一覧の並び順（作成日時の降順、同時刻はIDの降順）。 */
  private static final Sort DEFAULT_SORT =
      Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

  private final KanoEvaluationRepository kanoEvaluationRepository;

  public KanoEvaluationQueryService(KanoEvaluationRepository kanoEvaluationRepository) {
    this.kanoEvaluationRepository = kanoEvaluationRepository;
  }

  public Optional<KanoEvaluation> findById(@NonNull SnowflakeId id) {
    return kanoEvaluationRepository.findById(id);
  }

  /**
   * Kano評価の一覧を取得する。条件が null の場合は、その条件では絞り込まない。分類を指定しない場合は未評価（分類が未設定）の Kano評価も含む。
   *
   * @param requestId 評価対象の要望のID
   * @param classification Kano分類
   * @return 作成日時→IDの降順（新着順）に並んだ Kano評価
   */
  public List<KanoEvaluation> search(
      @Nullable SnowflakeId requestId, @Nullable KanoClassification classification) {
    if (requestId != null && classification != null) {
      return kanoEvaluationRepository.findByRequestIdAndClassification(
          requestId, classification, DEFAULT_SORT);
    }
    if (requestId != null) {
      return kanoEvaluationRepository.findByRequestId(requestId, DEFAULT_SORT);
    }
    if (classification != null) {
      return kanoEvaluationRepository.findByClassification(classification, DEFAULT_SORT);
    }
    return kanoEvaluationRepository.findAll(DEFAULT_SORT);
  }
}
