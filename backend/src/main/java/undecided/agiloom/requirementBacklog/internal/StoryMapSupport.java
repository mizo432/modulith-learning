package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Component;
import undecided.agiloom.requirementBacklog.spi.StoryMap;
import undecided.agiloom.requirementBacklog.spi.StoryMapStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Story Mapの共通サポート（UC-BL-023 第1段）。
 *
 * <p>チーム・マップの取得と権限判定を集約します。編集はチームメンバー（POと開発者＝ACT-02／ACT-04）のみ、
 * 参照はチームメンバーとステークホルダーが可能です（UCの制約事項2・3）。
 */
@Component
class StoryMapSupport {

  private final StoryMapRepository storyMapRepository;
  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;

  StoryMapSupport(
      @NonNull StoryMapRepository storyMapRepository,
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository) {
    this.storyMapRepository = storyMapRepository;
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
  }

  /** スクラムチームのサブセットを取得します。存在しない場合は 400 相当の例外をスローします。 */
  ScrumTeamSubset requireTeam(@NonNull SnowflakeId scrumTeamId) {
    return scrumTeamSubsetRepository
        .findById(scrumTeamId)
        .orElseThrow(() -> new IllegalArgumentException("Scrum team not found: " + scrumTeamId));
  }

  /** Story Mapを取得します。存在しない場合は 400 相当の例外をスローします。 */
  StoryMap requireMap(@NonNull SnowflakeId storyMapId) {
    return storyMapRepository
        .findById(storyMapId)
        .orElseThrow(() -> new IllegalArgumentException("Story map not found: " + storyMapId));
  }

  /**
   * 操作者がマップの編集権限（チームメンバー）を持つことを確認します。 公開済みマップは編集できないため、状態もあわせて確認します（第4段 #1127）。
   */
  void requireEditor(@NonNull StoryMap storyMap, @NonNull SnowflakeId actorEmployeeId) {
    requireTeamMember(storyMap, actorEmployeeId);
    if (storyMap.getStatus() == StoryMapStatus.PUBLISHED) {
      throw new IllegalStateException(
          "Published story map cannot be edited: " + storyMap.getId());
    }
  }

  /** 操作者がチームメンバーであることを確認します（公開済みマップにも可能な操作用）。 */
  void requireTeamMember(@NonNull StoryMap storyMap, @NonNull SnowflakeId actorEmployeeId) {
    ScrumTeamSubset team = requireTeam(storyMap.getScrumTeamId());
    if (!team.isTeamMember(actorEmployeeId)) {
      throw new BacklogItemPermissionDeniedException(
          "Only team members can edit a story map");
    }
  }

  /** 操作者がプロダクトオーナーであることを確認します（公開は PO のみ、SCR-007 権限定義）。 */
  void requireProductOwner(@NonNull StoryMap storyMap, @NonNull SnowflakeId actorEmployeeId) {
    ScrumTeamSubset team = requireTeam(storyMap.getScrumTeamId());
    if (!team.isPo(actorEmployeeId)) {
      throw new BacklogItemPermissionDeniedException(
          "Only the product owner can publish a story map");
    }
  }

  /** 操作者がマップの参照権限（チームメンバーまたはステークホルダー）を持つことを確認します。 */
  void requireViewer(@NonNull StoryMap storyMap, @NonNull SnowflakeId actorEmployeeId) {
    ScrumTeamSubset team = requireTeam(storyMap.getScrumTeamId());
    requireViewer(team, actorEmployeeId);
  }

  /** マップの最終更新情報を記録します（配下の変更時に使用）。 */
  void touchMap(@NonNull StoryMap storyMap, @NonNull SnowflakeId actorEmployeeId, @NonNull LocalDateTime now) {
    storyMap.touch(actorEmployeeId, now);
    storyMapRepository.save(storyMap);
  }

  /** 操作者がチームの参照権限を持つことを確認します。 */
  void requireViewer(@NonNull ScrumTeamSubset team, @NonNull SnowflakeId actorEmployeeId) {
    if (!team.isTeamMember(actorEmployeeId) && !team.isStakeholder(actorEmployeeId)) {
      throw new BacklogItemPermissionDeniedException(
          "Only team members and stakeholders can view a story map");
    }
  }
}
