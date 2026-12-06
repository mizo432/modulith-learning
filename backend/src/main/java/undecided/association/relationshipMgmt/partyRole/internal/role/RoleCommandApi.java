package undecided.association.relationshipMgmt.partyRole.internal.role;

import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;
import undecided.association.relationshipMgmt.partyRole.spi.role.Role;
import undecided.supporting.snowflake.SnowflakeId;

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

  /**
   * ロール定義を更新します（UC-AS-PARTY-ROLE-002）。
   *
   * @param roleId 更新対象のロールID
   * @param role 更新後のロール定義
   * @return 204 No Contentレスポンス
   */
  @PutMapping("/{roleId}")
  ResponseEntity<Void> put(@PathVariable SnowflakeId roleId, @RequestBody Role role) {
    command.update(roleId, role);
    return ResponseEntity.noContent().build();
  }
}
