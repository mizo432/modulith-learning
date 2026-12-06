package undecided.association.relationshipMgmt.party.command;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.association.relationshipMgmt.party.repository.OrgRepository;
import undecided.association.relationshipMgmt.spi.party.org.Org;
import undecided.association.relationshipMgmt.spi.party.org.OrgStatus;
import undecided.association.relationshipMgmt.spi.party.org.dto.InvalidateOrgCommand;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 組織無効化のコマンドサービスです。
 *
 * <p>対象のOrgエンティティの状態をINACTIVEに変更し、データベースに保存します。
 */
@RequiredArgsConstructor
@Service
public class InvalidateOrgCommandService implements InvalidateOrgCommand {

  private final OrgRepository orgRepository;

  /**
   * 組織を無効化します。
   *
   * @param partyId 無効化対象のパーティID
   * @throws IllegalArgumentException partyIdがnullの場合、または対象の組織が存在しない場合
   * @throws IllegalStateException 対象の組織が既に無効化されている場合
   */
  @Override
  @Transactional
  public void invalidate(SnowflakeId partyId) {
    if (partyId == null) {
      throw new IllegalArgumentException("partyIdは必須です");
    }

    Org org =
        orgRepository
            .findById(partyId)
            .orElseThrow(
                () -> new IllegalArgumentException("指定されたOrgが存在しません: " + partyId));

    if (OrgStatus.INACTIVE.equals(org.getStatus())) {
      throw new IllegalStateException("指定されたOrgは既に無効化されています: " + partyId);
    }

    org.deactivate();
    orgRepository.save(org);
  }
}
