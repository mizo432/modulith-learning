package undecided.agiloom.productDiscovery.internal.query;

import java.util.Optional;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.productDiscovery.internal.ProductVisionRepository;
import undecided.agiloom.productDiscovery.spi.ProductVision;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Vision参照クエリサービス。 */
@Service
@Transactional(readOnly = true)
public class ProductVisionQueryService {

  private final ProductVisionRepository productVisionRepository;

  public ProductVisionQueryService(ProductVisionRepository productVisionRepository) {
    this.productVisionRepository = productVisionRepository;
  }

  public Optional<ProductVision> findById(@NonNull SnowflakeId id) {
    return productVisionRepository.findById(id);
  }

  /** 現在のProduct Vision（プロダクト全体で1つだけ作成される）を取得する。 */
  public Optional<ProductVision> findCurrent() {
    return productVisionRepository.findAll().stream().findFirst();
  }
}
