package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 改善アクション（INF-AD-09）の参照サービス。各メソッドの用途はメソッドの Javadoc に書く。
 *
 * <p>参照（UC-AD-021）は関連アクターの ACT-01〜ACT-05 の全員に許すため、プロダクトでの役割で絞り込まない
 * （docs/plans/issue-794-plan.md V2）。参照は状態を変えず、イベントも発行しない（UC-AD-021 関連イベント「-」）。
 */
@Service
@Transactional(readOnly = true)
class ImprovementActionQueryService {

  private final ImprovementActionRepository improvementActionRepository;
  private final RetrospectiveRepository retrospectiveRepository;

  ImprovementActionQueryService(
      ImprovementActionRepository improvementActionRepository,
      RetrospectiveRepository retrospectiveRepository) {
    this.improvementActionRepository = improvementActionRepository;
    this.retrospectiveRepository = retrospectiveRepository;
  }

  /** ID で改善アクションを返す。改善アクションのコマンド API が保存した改善アクションを読み直して応答にするために使う。 */
  Optional<ImprovementAction> findById(SnowflakeId id) {
    return improvementActionRepository.findById(id);
  }

  /**
   * 改善アクションの一覧を、状態やレトロスペクティブで絞り込まずに、作成日時の降順・同じ時刻なら ID の降順で返す（UC-AD-021 基本
   * フロー2）。
   */
  List<ImprovementAction> findAll() {
    return improvementActionRepository.findAllByOrderByCreatedAtDescIdDesc();
  }

  /**
   * レトロスペクティブに属する改善アクションを返す（UC-AD-021 基本フロー3・4）。レトロスペクティブの存在を先に確かめ、レトロスペク
   * ティブがない場合と改善アクションがない場合を 404 の文言で区別する。
   *
   * @throws jakarta.persistence.EntityNotFoundException レトロスペクティブが存在しない場合、またはレトロスペクティブに指定した ID の
   *     改善アクションがない（別のレトロスペクティブに属する場合を含む）場合
   */
  ImprovementAction getByRetrospectiveIdAndId(
      SnowflakeId retrospectiveId, SnowflakeId improvementActionId) {
    retrospectiveRepository
        .findById(retrospectiveId)
        .orElseThrow(() -> NotFoundExceptions.retrospective(retrospectiveId));
    return improvementActionRepository
        .findByIdAndRetrospectiveId(improvementActionId, retrospectiveId)
        .orElseThrow(
            () -> NotFoundExceptions.improvementActionOf(retrospectiveId, improvementActionId));
  }
}
