package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * リリースノートの参照サービス。
 *
 * <p>参照（UC-AD-006）はログインユーザー全員に許すため（UC-AD-006 制約1、関連アクターに ACT-01 従業員・ACT-05 トラッキング担当を
 * 含む）、プロダクトでの役割で絞り込まない。
 */
@Service
@Transactional(readOnly = true)
class ReleaseNoteQueryService {

  private final ReleaseNoteRepository releaseNoteRepository;
  private final ReleasePlanRepository releasePlanRepository;

  ReleaseNoteQueryService(
      ReleaseNoteRepository releaseNoteRepository, ReleasePlanRepository releasePlanRepository) {
    this.releaseNoteRepository = releaseNoteRepository;
    this.releasePlanRepository = releasePlanRepository;
  }

  /** ID でリリースノートを返す。 */
  Optional<ReleaseNote> findById(SnowflakeId id) {
    return releaseNoteRepository.findById(id);
  }

  /**
   * リリースノートの一覧を、作成日時の降順・同じ時刻なら ID の降順で、対象のリリース計画と組にして返す（UC-AD-006 基本フロー2）。
   * 計画はノートごとに取得せず、まとめて 1 回で取得する。
   */
  List<ReleaseNoteView> findAll() {
    List<ReleaseNote> notes = releaseNoteRepository.findAllByOrderByCreatedAtDescIdDesc();
    Map<SnowflakeId, ReleasePlan> plansById =
        StreamSupport.stream(
                releasePlanRepository
                    .findAllById(notes.stream().map(ReleaseNote::getReleasePlanId).toList())
                    .spliterator(),
                false)
            .collect(Collectors.toMap(ReleasePlan::getId, Function.identity()));
    return notes.stream().map(note -> new ReleaseNoteView(note, planOf(note, plansById))).toList();
  }

  /**
   * リリース計画のリリースノートを、その計画と組にして返す（UC-AD-006 基本フロー3・4）。
   *
   * @throws jakarta.persistence.EntityNotFoundException リリース計画が存在しない場合、または計画にリリースノートがない場合
   */
  ReleaseNoteView getByReleasePlanId(SnowflakeId releasePlanId) {
    ReleasePlan plan =
        releasePlanRepository
            .findById(releasePlanId)
            .orElseThrow(() -> NotFoundExceptions.releasePlan(releasePlanId));
    ReleaseNote note =
        releaseNoteRepository
            .findByReleasePlanId(releasePlanId)
            .orElseThrow(() -> NotFoundExceptions.releaseNoteOf(releasePlanId));
    return new ReleaseNoteView(note, plan);
  }

  /**
   * ノートの対象の計画を返す。release_notes.release_plan_id は releases への FK を持つため計画は必ずある。見つからなければデータの
   * 不整合として失敗させ、計画のないノートを黙って返さない。
   */
  private static ReleasePlan planOf(ReleaseNote note, Map<SnowflakeId, ReleasePlan> plansById) {
    return Objects.requireNonNull(
        plansById.get(note.getReleasePlanId()),
        () ->
            "Release plan of release note not found: release plan "
                + note.getReleasePlanId().value());
  }
}
