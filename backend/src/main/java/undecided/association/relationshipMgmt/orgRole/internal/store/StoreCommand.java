package undecided.association.relationshipMgmt.orgRole.internal.store;

import undecided.association.relationshipMgmt.orgRole.spi.Store;

/** 店舗情報の変更（Command）を担当するインターフェースです。 */
public interface StoreCommand {

  /**
   * 店舗を登録します。
   *
   * @param store 登録する店舗
   */
  void insert(Store store);
}
