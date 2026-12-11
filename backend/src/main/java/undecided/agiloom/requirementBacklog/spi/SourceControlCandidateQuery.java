package undecided.agiloom.requirementBacklog.spi;

import java.util.List;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 他モジュールから ES-03（ソース管理システム）の関連付け候補を取得するためのクエリ（UC-SP-018）。
 *
 * <p>リポジトリ設定はバックログ項目が属するスクラムチーム単位で持つため、候補はバックログ項目IDから取得する。
 */
public interface SourceControlCandidateQuery {

  /**
   * バックログ項目が属するチームのリポジトリから、指定した種別の関連付け候補を取得する。
   *
   * @param backlogItemId バックログ項目ID
   * @param linkType 種別
   * @return 関連付け候補の一覧
   * @throws IllegalStateException バックログ項目が存在しない、またはチームのリポジトリ設定が無い（ES-03 と未連携）場合
   * @throws SourceControlExternalException ES-03 への接続や応答に失敗した場合
   */
  List<SourceControlCandidate> fetchCandidates(
      @NonNull SnowflakeId backlogItemId, @NonNull SourceControlLinkType linkType);
}
