package undecided.association.relationshipMgmt.orgRole.internal.organization;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.jspecify.annotations.Nullable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import undecided.association.relationshipMgmt.orgRole.spi.Organization;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 組織情報の変更（Command）を担当するREST APIコントローラーです。
 *
 * <p>CQRSパターンに従い、書き込み操作のみを担当します。
 */
@RestController
@RequestMapping("/api/organizations")
@RequiredArgsConstructor
public class OrganizationCommandApi {
  private final OrganizationCommand command;

  /**
   * 組織の基本情報を更新します（UC-AS-ORG-002）。
   *
   * @param id 更新対象の組織ID（文字列で受け取りSnowflakeIdに変換）
   * @param organization 更新後の組織情報
   * @return 204 No Contentレスポンス
   */
  @PutMapping("/{id}")
  ResponseEntity<Void> put(@PathVariable("id") String id, @RequestBody Organization organization) {
    command.update(SnowflakeId.of(Long.parseLong(id)), organization);
    return ResponseEntity.noContent().build();
  }

  /**
   * 組織を無効化します（UC-AS-ORG-003）。
   *
   * @param id 無効化対象の組織ID（文字列で受け取りSnowflakeIdに変換）
   * @return 204 No Contentレスポンス
   */
  /**
   * 組織の親組織を変更します（UC-AS-ORG-011）。
   *
   * @param id 変更対象の組織ID（文字列で受け取りSnowflakeIdに変換）
   * @param request 新しい親組織IDを含むリクエスト。parentOrganizationId が null の場合はルート組織にします
   * @return 204 No Contentレスポンス
   */
  @PatchMapping("/{id}/parent")
  ResponseEntity<Void> changeParent(
      @PathVariable("id") String id, @RequestBody ChangeParentRequest request) {
    command.changeParent(SnowflakeId.of(Long.parseLong(id)), request.parentOrganizationId());
    return ResponseEntity.noContent().build();
  }

  /** 親組織変更リクエストです。 */
  public record ChangeParentRequest(@Nullable SnowflakeId parentOrganizationId) {}

  @PostMapping("/{id}/deactivate")
  ResponseEntity<Void> deactivate(@PathVariable("id") String id) {
    command.deactivate(SnowflakeId.of(Long.parseLong(id)));
    return ResponseEntity.noContent().build();
  }
}
