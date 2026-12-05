package undecided.association.relationshipMgmt.orgRole.internal.store;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import undecided.association.relationshipMgmt.orgRole.spi.Store;
import undecided.association.relationshipMgmt.orgRole.spi.StoreQuery;

/**
 * 店舗情報の取得（Query）を担当するREST APIコントローラーです。
 *
 * <p>CQRSパターンに従い、読み取り操作のみを担当します。
 */
@RestController
@RequestMapping("/api/stores")
@RequiredArgsConstructor
public class StoreQueryApi {
  private final StoreQuery query;

  /**
   * 店舗の一覧を取得します。会社コードが指定された場合はその会社に属する店舗のみを返します。
   *
   * @param companyCode 所属会社の組織コード（任意）
   * @return 店舗オブジェクトのリスト
   */
  @GetMapping
  List<Store> findAll(@RequestParam(name = "companyCode", required = false) String companyCode) {
    if (companyCode == null || companyCode.isBlank()) {
      return query.findAll();
    }
    return query.findByCompanyCode(companyCode);
  }
}
