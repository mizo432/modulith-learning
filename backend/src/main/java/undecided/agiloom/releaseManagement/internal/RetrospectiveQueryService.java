package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * レトロスペクティブ（INF-AD-08）の参照サービス。各メソッドの用途はメソッドの Javadoc に書く。
 *
 * <p>参照（UC-AD-018）は関連アクター ACT-01〜ACT-05 の全員に許すため、プロダクトでの役割を判定しない（docs/plans/issue-791-plan.md
 * X1・X2）。前置条件はレトロスペクティブの存在だけのため、スプリントの存在も確かめない。
 */
@Service
@Transactional(readOnly = true)
class RetrospectiveQueryService {

  private final RetrospectiveRepository retrospectiveRepository;

  RetrospectiveQueryService(RetrospectiveRepository retrospectiveRepository) {
    this.retrospectiveRepository = retrospectiveRepository;
  }

  /** ID でレトロスペクティブを返す。記録のコマンド API が保存したレトロスペクティブを読み直して応答にするために使う。 */
  Optional<Retrospective> findById(SnowflakeId id) {
    return retrospectiveRepository.findById(id);
  }

  /**
   * レトロスペクティブの一覧を返す（UC-AD-018 基本フロー2）。状態・スプリントで絞り込まず（X5）、作成日時の降順、同じ時刻なら ID の
   * 降順で返す。
   */
  List<Retrospective> findAll() {
    return retrospectiveRepository.findAllByOrderByCreatedAtDescIdDesc();
  }

  /**
   * スプリントのレトロスペクティブを返す（UC-AD-018 基本フロー3・4）。
   *
   * @throws jakarta.persistence.EntityNotFoundException スプリントにレトロスペクティブがない場合
   */
  Retrospective getBySprintId(SnowflakeId sprintId) {
    return retrospectiveRepository
        .findBySprintId(sprintId)
        .orElseThrow(() -> NotFoundExceptions.retrospectiveOf(sprintId));
  }
}
