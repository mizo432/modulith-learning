package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.CrudRepository;
import undecided.agiloom.requirementBacklog.spi.BacklogItemSourceControlLink;
import undecided.agiloom.requirementBacklog.spi.SourceControlLinkType;
import undecided.supporting.snowflake.SnowflakeId;

/** バックログ項目のソース管理情報リンクのリポジトリ。 */
interface BacklogItemSourceControlLinkRepository
    extends CrudRepository<BacklogItemSourceControlLink, SnowflakeId> {

  /** バックログ項目に紐づくリンクを作成順に取得する。 */
  List<BacklogItemSourceControlLink> findByBacklogItemIdOrderByCreatedAtAsc(
      SnowflakeId backlogItemId);

  /** 項目・種別・識別子の組み合わせでリンクを取得する（重複チェック用）。 */
  Optional<BacklogItemSourceControlLink> findByBacklogItemIdAndLinkTypeAndIdentifier(
      SnowflakeId backlogItemId, SourceControlLinkType linkType, String identifier);
}
