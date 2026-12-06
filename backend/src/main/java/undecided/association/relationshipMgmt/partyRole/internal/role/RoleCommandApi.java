package undecided.association.relationshipMgmt.partyRole.internal.role;

import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;
import undecided.association.relationshipMgmt.partyRole.spi.role.Role;

/**
 * ロール定義の変更（Command）を担当するREST APIコントローラーです。
 *
 * <p>CQRSパターンに従い、書き込み操作のみを担当します。
 */
@RestController
@RequestMapping("/api/roles")
@RequiredArgsConstructor
public class RoleCommandApi {
  private final RoleCommand command;

  /**
   * 新規ロール定義を作成します（UC-AS-PARTY-ROLE-001）。
   *
   * @param role 作成するロール定義
   * @param uriComponentsBuilder URI構築用ビルダー
   * @return 201 Createdレスポンス（Locationヘッダーに新規リソースのURIを含む）
   */
  @PostMapping
  ResponseEntity<Void> post(@RequestBody Role role, UriComponentsBuilder uriComponentsBuilder) {
    command.insert(role);
    URI uri = uriComponentsBuilder.path("api/roles/{roleId}").build(role.getRoleId().value());
    return ResponseEntity.created(uri).build();
  }
}
