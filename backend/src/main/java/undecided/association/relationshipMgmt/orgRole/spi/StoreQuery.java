package undecided.association.relationshipMgmt.orgRole.spi;

import java.util.List;

/** 店舗情報を取得するためのクエリインターフェースです。 */
public interface StoreQuery {

  /**
   * 全ての店舗情報を取得します。
   *
   * @return 全ての店舗データのリスト
   */
  List<Store> findAll();

  /**
   * 指定された会社コードに属する店舗情報を取得します。
   *
   * @param companyCode 所属会社の組織コード
   * @return その会社に属する店舗データのリスト。会社コードに該当する組織が存在しない場合は空リスト
   */
  List<Store> findByCompanyCode(String companyCode);
}
