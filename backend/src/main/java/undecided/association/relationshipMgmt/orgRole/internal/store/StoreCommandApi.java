package undecided.association.relationshipMgmt.orgRole.internal.store;

import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;
import undecided.association.relationshipMgmt.orgRole.spi.Store;

/**
 * 店舗情報の変更（Command）を担当するREST APIコントローラーです。
 *
 * <p>CQRSパターンに従い、書き込み操作のみを担当します。
 */
@RestController
@RequestMapping("/api/stores")
@RequiredArgsConstructor
public class StoreCommandApi {
  private final StoreCommand command;

  /**
   * 新規店舗を作成します（UC-AS-ORG-005）。
   *
   * @param store 作成する店舗情報
   * @param uriComponentsBuilder URI構築用ビルダー
   * @return 201 Createdレスポンス（Locationヘッダーに新規リソースのURIを含む）
   */
  @PostMapping
  ResponseEntity<Void> post(@RequestBody Store store, UriComponentsBuilder uriComponentsBuilder) {
    command.insert(store);
    URI uri = uriComponentsBuilder.path("api/stores/{storeId}").build(store.getStoreId().value());
    return ResponseEntity.created(uri).build();
  }
}
