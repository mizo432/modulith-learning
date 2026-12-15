package undecided.agiloom.releaseManagement.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * レトロスペクティブ（INF-AD-08）のリポジトリ。同時の記録による一意制約違反をサービスの中で検出するため、{@code saveAndFlush} を
 * 持つ {@link JpaRepository} を継承する。各メソッドの用途はメソッドの Javadoc に書く。
 */
interface RetrospectiveRepository extends JpaRepository<Retrospective, SnowflakeId> {

  /** スプリントにレトロスペクティブがあるかを返す（INF-AD-08 単一性: 1 つのスプリントにレトロスペクティブは 1 つ）。 */
  boolean existsBySprintId(SnowflakeId sprintId);

  /** スプリントのレトロスペクティブを返す（UC-AD-018 詳細の参照）。1 つのスプリントにレトロスペクティブは 1 つだけ。 */
  Optional<Retrospective> findBySprintId(SnowflakeId sprintId);

  /** 一覧の参照（UC-AD-018）。作成日時の降順、同じ時刻なら ID の降順で、毎回同じ順に返す。 */
  List<Retrospective> findAllByOrderByCreatedAtDescIdDesc();
}
