package undecided.association.relationshipMgmt.party.command;

import com.github.mizo432.shared.exception.NotFoundBusinessException;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.association.relationshipMgmt.party.repository.OrgRepository;
import undecided.association.relationshipMgmt.spi.party.org.Org;
import undecided.association.relationshipMgmt.spi.party.org.OrgStatus;
import undecided.association.relationshipMgmt.spi.party.org.dto.OrgDto;
import undecided.association.relationshipMgmt.spi.party.org.dto.UpdateOrgCommand;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 組織更新のコマンドサービスです。
 *
 * <p>OrgDtoの内容で既存のOrgエンティティを更新し、データベースに保存します。
 * 状態（status）は無効化のユースケース（UC-AS-PARTY-003）で変更するため更新対象外です。
 */
@RequiredArgsConstructor
@Service
public class UpdateOrgCommandService implements UpdateOrgCommand {

  private final OrgRepository orgRepository;

  /**
   * 組織を更新します。
   *
   * @param partyId 更新対象のパーティID
   * @param orgDto 組織情報のDTO。orgName、orgCode、orgTypeCode、parentOrgIdが更新対象です。
   * @throws IllegalArgumentException partyIdやDTOがnullの場合、必須フィールドが未設定の場合、または親組織が存在しない場合
   * @throws NotFoundBusinessException 更新対象の組織が存在しない場合
   * @throws IllegalStateException 更新対象の組織が無効化されている場合（RL-AS-PARTY-04）
   */
  @Override
  @Transactional
  public void update(SnowflakeId partyId, OrgDto orgDto) {
    if (partyId == null) {
      throw new IllegalArgumentException("partyIdは必須です");
    }
    if (orgDto == null) {
      throw new IllegalArgumentException("OrgDtoはnullであってはいけません");
    }
    if (orgDto.getOrgName() == null || orgDto.getOrgName().isEmpty()) {
      throw new IllegalArgumentException("orgNameは必須です");
    }
    if (orgDto.getOrgCode() == null || orgDto.getOrgCode().isEmpty()) {
      throw new IllegalArgumentException("orgCodeは必須です");
    }
    if (orgDto.getOrgTypeCode() == null || orgDto.getOrgTypeCode().isEmpty()) {
      throw new IllegalArgumentException("orgTypeCodeは必須です");
    }

    Org org =
        orgRepository
            .findById(partyId)
            .orElseThrow(
                () ->
                    new NotFoundBusinessException(
                        "Org", "partyId", String.valueOf(partyId.value())));

    // RL-AS-PARTY-04: 無効化されたパーティーは更新できない
    if (OrgStatus.INACTIVE.equals(org.getStatus())) {
      throw new IllegalStateException("無効化されたパーティーは更新できません");
    }

    // 親組織IDがnullでない場合は、親組織の存在を確認する
    @Nullable SnowflakeId parentOrgId = orgDto.getParentOrgId();
    if (parentOrgId != null) {
      if (parentOrgId.equals(partyId)) {
        throw new IllegalArgumentException("自分自身を親組織に指定することはできません");
      }
      orgRepository
          .findById(parentOrgId)
          .orElseThrow(
              () -> new IllegalArgumentException("指定された親Orgが存在しません: " + parentOrgId));
    }

    org.update(orgDto.getOrgName(), orgDto.getOrgCode(), orgDto.getOrgTypeCode(), parentOrgId);
    orgRepository.save(org);
  }
}
