package undecided.association.relationshipMgmt.party.command;
import java.time.Clock;

import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.association.relationshipMgmt.party.repository.OrgRepository;
import undecided.association.relationshipMgmt.party.repository.OrgUnitRepository;
import undecided.association.relationshipMgmt.spi.party.orgUnit.dto.CreateOrgUnitCommand;
import undecided.association.relationshipMgmt.spi.party.org.Org;
import undecided.association.relationshipMgmt.spi.party.orgUnit.OrgUnit;
import undecided.association.relationshipMgmt.spi.party.orgUnit.dto.OrgUnitDto;
import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;
import undecided.supporting.snowflake.SnowflakeIdGenerator;
import org.jspecify.annotations.Nullable;

/**
 * 組織単位新規作成のコマンドサービスです。
 *
 * <p>OrgUnitDtoからOrgUnitエンティティを作成し、データベースに保存します。
 */
@RequiredArgsConstructor
@Service
public class CreateOrgUnitCommandService implements CreateOrgUnitCommand {

  private final OrgUnitRepository orgUnitRepository;
  private final OrgRepository orgRepository;
  private final SnowflakeIdGenerator snowflakeIdGenerator;
  private final Clock clock;

  /**
   * 組織単位を新規作成します。
   *
   * <p>受け取ったDTOからOrgUnitエンティティを作成し、リポジトリに保存します。
   *
   * @param orgUnitDto 組織単位情報のDTO。orgUnitName、orgUnitCode、orgUnitTypeCode、parentOrgUnitId、status、orgIdを含みます。
   * @throws IllegalArgumentException DTOがnullの場合、または必須フィールドが未設定の場合
   */
  @Override
  @Transactional
  public void create(OrgUnitDto orgUnitDto) {
    if (orgUnitDto == null) {
      throw new IllegalArgumentException("OrgUnitDtoはnullであってはいけません");
    }
    if (orgUnitDto.getOrgUnitName() == null || orgUnitDto.getOrgUnitName().isEmpty()) {
      throw new IllegalArgumentException("orgUnitNameは必須です");
    }
    if (orgUnitDto.getOrgUnitCode() == null || orgUnitDto.getOrgUnitCode().isEmpty()) {
      throw new IllegalArgumentException("orgUnitCodeは必須です");
    }
    if (orgUnitDto.getOrgUnitTypeCode() == null || orgUnitDto.getOrgUnitTypeCode().isEmpty()) {
      throw new IllegalArgumentException("orgUnitTypeCodeは必須です");
    }
    if (orgUnitDto.getStatus() == null || orgUnitDto.getStatus().isEmpty()) {
      throw new IllegalArgumentException("statusは必須です");
    }
    if (orgUnitDto.getOrgId() == null) {
      throw new IllegalArgumentException("orgIdは必須です");
    }

    Org org = orgRepository.findById(orgUnitDto.getOrgId()).orElseThrow(
        () -> new IllegalArgumentException("指定されたOrgが存在しません: " + orgUnitDto.getOrgId())
    );

    // 親組織単位IDがnullでない場合は、親組織単位の存在を確認する
    @Nullable SnowflakeId parentOrgUnitId = orgUnitDto.getParentOrgUnitId();
    if (parentOrgUnitId != null) {
      orgUnitRepository.findById(parentOrgUnitId).orElseThrow(
          () -> new IllegalArgumentException("指定された親OrgUnitが存在しません: " + parentOrgUnitId)
      );
    }

    OrgUnit orgUnit = OrgUnit.create(
        SnowflakeId.of(snowflakeIdGenerator.nextId()),
        Objects.requireNonNull(orgUnitDto.getOrgUnitCode().value()),
        LocalDateTime.now(clock),
        orgUnitDto.getOrgUnitName(),
        orgUnitDto.getOrgUnitCode(),
        orgUnitDto.getOrgUnitTypeCode(),
        parentOrgUnitId,
        orgUnitDto.getStatus(),
        org
    );
    orgUnitRepository.save(orgUnit);
  }
}
