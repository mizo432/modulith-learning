package undecided.association.relationshipMgmt.party.command;

import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.association.relationshipMgmt.party.repository.PersonRepository;
import undecided.association.relationshipMgmt.spi.party.person.Person;
import undecided.association.relationshipMgmt.spi.party.person.dto.InvalidatePersonCommand;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 個人無効化のコマンドサービスです。
 *
 * <p>個人には状態を持たせないため、無効化はPartyの有効終了日（validTo）に現在日時を設定して表します。
 */
@RequiredArgsConstructor
@Service
public class InvalidatePersonCommandService implements InvalidatePersonCommand {

  private final PersonRepository personRepository;
  private final Clock clock;

  /**
   * 個人を無効化します。
   *
   * @param partyId 無効化対象のパーティID
   * @throws IllegalArgumentException partyIdがnullの場合、または対象の個人が存在しない場合
   * @throws IllegalStateException 対象の個人が既に無効化されている場合
   */
  @Override
  @Transactional
  public void invalidate(SnowflakeId partyId) {
    if (partyId == null) {
      throw new IllegalArgumentException("partyIdは必須です");
    }

    Person person =
        personRepository
            .findById(partyId)
            .orElseThrow(
                () -> new IllegalArgumentException("指定されたPersonが存在しません: " + partyId));

    LocalDateTime now = LocalDateTime.now(clock);
    if (person.getValidTo() != null && !person.getValidTo().isAfter(now)) {
      throw new IllegalStateException("指定されたPersonは既に無効化されています: " + partyId);
    }

    person.invalidate(now);
    personRepository.save(person);
  }
}
