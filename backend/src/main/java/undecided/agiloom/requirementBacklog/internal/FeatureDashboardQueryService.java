package undecided.agiloom.requirementBacklog.internal;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.requirementBacklog.spi.BacklogItem;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelation;
import undecided.agiloom.requirementBacklog.spi.BacklogItemRelationType;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.agiloom.requirementBacklog.spi.Feature;
import undecided.agiloom.requirementBacklog.spi.FeatureBacklogItem;
import undecided.agiloom.requirementBacklog.spi.FeatureStatus;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Featureダッシュボードの集計クエリサービス（UC-BL-026、INF-BL-22）。
 *
 * <p>集計は読み取り時に計算し、永続化しない。参照権限はチームメンバーとステークホルダー（ACT-02〜ACT-05）。
 *
 * <p>価値の実現状況は Feature Goal の実体が存在しないため Feature の状態から導出し、スコアは持たない。
 * 依存関係は項目関連付け（INF-BL-07）のうち種別が依存で、関連元が Feature 配下の項目であるものを数え、
 * 未解決は関連先の項目が完了していないものとする。
 */
@Service
@Transactional(readOnly = true)
class FeatureDashboardQueryService {

  private final ScrumTeamSubsetRepository scrumTeamSubsetRepository;
  private final FeatureRepository featureRepository;
  private final FeatureBacklogItemRepository featureBacklogItemRepository;
  private final BacklogItemRepository backlogItemRepository;
  private final BacklogItemRelationRepository backlogItemRelationRepository;
  private final Clock clock;

  FeatureDashboardQueryService(
      @NonNull ScrumTeamSubsetRepository scrumTeamSubsetRepository,
      @NonNull FeatureRepository featureRepository,
      @NonNull FeatureBacklogItemRepository featureBacklogItemRepository,
      @NonNull BacklogItemRepository backlogItemRepository,
      @NonNull BacklogItemRelationRepository backlogItemRelationRepository,
      @NonNull Clock clock) {
    this.scrumTeamSubsetRepository = scrumTeamSubsetRepository;
    this.featureRepository = featureRepository;
    this.featureBacklogItemRepository = featureBacklogItemRepository;
    this.backlogItemRepository = backlogItemRepository;
    this.backlogItemRelationRepository = backlogItemRelationRepository;
    this.clock = clock;
  }

  /**
   * チームのFeatureダッシュボード集計を取得します。
   *
   * @param scrumTeamId スクラムチームID
   * @param actorEmployeeId 取得する従業員のID
   * @return ダッシュボード集計
   * @throws IllegalArgumentException チームが存在しない場合
   * @throws BacklogItemPermissionDeniedException メンバーでもステークホルダーでもない場合
   */
  public FeatureDashboardData getDashboard(
      @NonNull SnowflakeId scrumTeamId, @NonNull SnowflakeId actorEmployeeId) {
    return getDashboard(scrumTeamId, actorEmployeeId, FeatureDashboardFilter.none());
  }

  /**
   * フィルタ条件付きでチームのFeatureダッシュボード集計を取得します（UC-BL-027）。
   *
   * <p>集計情報（総数・状態別カウント）は絞り込み後のFeature集合に対して計算する。
   *
   * @param scrumTeamId スクラムチームID
   * @param actorEmployeeId 取得する従業員のID
   * @param filter フィルタ条件
   * @return ダッシュボード集計
   * @throws IllegalArgumentException チームが存在しない場合、または期間の開始日が終了日より後の場合
   * @throws BacklogItemPermissionDeniedException メンバーでもステークホルダーでもない場合
   */
  public FeatureDashboardData getDashboard(
      @NonNull SnowflakeId scrumTeamId,
      @NonNull SnowflakeId actorEmployeeId,
      @NonNull FeatureDashboardFilter filter) {
    ScrumTeamSubset team =
        scrumTeamSubsetRepository
            .findById(scrumTeamId)
            .orElseThrow(
                () -> new IllegalArgumentException("Scrum team not found: " + scrumTeamId));
    if (!team.isTeamMember(actorEmployeeId) && !team.isStakeholder(actorEmployeeId)) {
      throw new BacklogItemPermissionDeniedException(
          "Only team members or stakeholders can view the feature dashboard");
    }
    if (filter.updatedFrom() != null
        && filter.updatedTo() != null
        && filter.updatedFrom().isAfter(filter.updatedTo())) {
      throw new IllegalArgumentException("updatedFrom must not be after updatedTo");
    }
    List<Feature> features =
        featureRepository.findByScrumTeamId(scrumTeamId).stream()
            .filter(feature -> matches(feature, filter))
            .toList();
    List<FeatureDashboardEntry> entries = features.stream().map(this::toEntry).toList();
    int planned = 0;
    int inProgress = 0;
    int done = 0;
    for (Feature feature : features) {
      switch (feature.getStatus()) {
        case PLANNED -> planned++;
        case IN_PROGRESS -> inProgress++;
        case DONE -> done++;
      }
    }
    return new FeatureDashboardData(
        scrumTeamId, features.size(), planned, inProgress, done, entries);
  }

  /**
   * Featureの進捗レポート（CSV）を生成します（UC-BL-029）。
   *
   * @param featureId 対象FeatureのID
   * @param actorEmployeeId 出力する従業員のID
   * @return CSV形式のレポート
   */
  public String generateProgressReport(
      @NonNull SnowflakeId featureId, @NonNull SnowflakeId actorEmployeeId) {
    Feature feature =
        featureRepository
            .findById(featureId)
            .orElseThrow(() -> new IllegalArgumentException("Feature not found: " + featureId));
    ScrumTeamSubset team =
        scrumTeamSubsetRepository
            .findById(feature.getScrumTeamId())
            .orElseThrow(
                () ->
                    new IllegalArgumentException(
                        "Scrum team not found: " + feature.getScrumTeamId()));
    if (!team.isTeamMember(actorEmployeeId) && !team.isStakeholder(actorEmployeeId)) {
      throw new BacklogItemPermissionDeniedException(
          "Only team members or stakeholders can output the feature progress report");
    }
    FeatureDashboardEntry entry = toEntry(feature);
    StringBuilder csv = new StringBuilder();
    csv.append("Feature進捗レポート\n");
    csv.append("項目,値\n");
    appendRow(csv, "Feature名", entry.featureName());
    appendRow(csv, "状態", entry.status().label());
    appendRow(csv, "説明", feature.getDescription());
    appendRow(csv, "最終更新", String.valueOf(entry.updatedAt()));
    appendRow(csv, "出力日時", String.valueOf(LocalDateTime.now(clock)));
    appendRow(csv, "開発進捗（Story総数）", String.valueOf(entry.storyTotalCount()));
    appendRow(csv, "開発進捗（完了）", String.valueOf(entry.storyCompletedCount()));
    appendRow(csv, "開発進捗（進行中）", String.valueOf(entry.storyInProgressCount()));
    appendRow(csv, "開発進捗（未着手）", String.valueOf(entry.storyPendingCount()));
    appendRow(csv, "価値の実現状況", entry.valueRealizationStatus());
    appendRow(csv, "提供準備状況", entry.releaseReadinessStatus());
    appendRow(csv, "依存関係（総数）", String.valueOf(entry.dependencyCount()));
    appendRow(csv, "依存関係（未解決）", String.valueOf(entry.unresolvedDependencyCount()));
    appendRow(csv, "リリース見通し", releaseOutlook(entry.releaseReadinessStatus()));
    return csv.toString();
  }

  /** 提供準備状況からリリース見通しを導出します。リリース予定の実体がないための導出です。 */
  private static String releaseOutlook(String releaseReadinessStatus) {
    return switch (releaseReadinessStatus) {
      case "提供準備完了" -> "提供可能";
      case "依存関係の解決待ち" -> "依存関係の解決後に提供可能";
      default -> "開発完了後に提供可能";
    };
  }

  private static void appendRow(StringBuilder csv, String label, @Nullable String value) {
    csv.append(escapeCsv(label)).append(',').append(escapeCsv(value)).append('\n');
  }

  /** CSVの値をエスケープします。カンマ・引用符・改行を含む場合は引用符で囲み、引用符を二重化します。 */
  private static String escapeCsv(@Nullable String value) {
    if (value == null) {
      return "";
    }
    if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
      return "\"" + value.replace("\"", "\"\"") + "\"";
    }
    return value;
  }

  /** フィルタ条件にFeatureが一致するか判定します。期間は updatedAt の日付で判定し、境界日を含みます。 */
  private boolean matches(Feature feature, FeatureDashboardFilter filter) {
    if (filter.status() != null && feature.getStatus() != filter.status()) {
      return false;
    }
    LocalDate updatedDate = feature.getUpdatedAt().toLocalDate();
    if (filter.updatedFrom() != null && updatedDate.isBefore(filter.updatedFrom())) {
      return false;
    }
    return filter.updatedTo() == null || !updatedDate.isAfter(filter.updatedTo());
  }

  private FeatureDashboardEntry toEntry(Feature feature) {
    List<FeatureBacklogItem> associations =
        featureBacklogItemRepository.findByFeatureId(feature.getId());
    List<SnowflakeId> itemIds =
        associations.stream().map(FeatureBacklogItem::getBacklogItemId).toList();
    Map<SnowflakeId, BacklogItem> itemById = new HashMap<>();
    if (!itemIds.isEmpty()) {
      backlogItemRepository.findAllById(itemIds).forEach(item -> itemById.put(item.getId(), item));
    }
    int total = 0;
    int completed = 0;
    int inProgress = 0;
    for (SnowflakeId itemId : itemIds) {
      BacklogItem item = itemById.get(itemId);
      if (item == null) {
        continue;
      }
      total++;
      if (item.getStatus() == BacklogItemStatus.DONE) {
        completed++;
      } else if (item.getStatus() == BacklogItemStatus.IN_PROGRESS) {
        inProgress++;
      }
    }
    int pending = total - completed - inProgress;

    List<BacklogItemRelation> dependencies = new ArrayList<>();
    for (SnowflakeId itemId : itemIds) {
      for (BacklogItemRelation relation :
          backlogItemRelationRepository.findBySourceItemId(itemId)) {
        if (relation.getRelationType() == BacklogItemRelationType.DEPENDENCY) {
          dependencies.add(relation);
        }
      }
    }
    Set<SnowflakeId> missingTargetIds =
        dependencies.stream()
            .map(BacklogItemRelation::getTargetItemId)
            .filter(targetId -> !itemById.containsKey(targetId))
            .collect(Collectors.toSet());
    if (!missingTargetIds.isEmpty()) {
      backlogItemRepository
          .findAllById(missingTargetIds)
          .forEach(item -> itemById.put(item.getId(), item));
    }
    int unresolved = 0;
    for (BacklogItemRelation dependency : dependencies) {
      BacklogItem target = itemById.get(dependency.getTargetItemId());
      if (target == null || target.getStatus() != BacklogItemStatus.DONE) {
        unresolved++;
      }
    }

    String valueRealizationStatus =
        switch (feature.getStatus()) {
          case PLANNED -> "未実現";
          case IN_PROGRESS -> "実現中";
          case DONE -> "実現済み";
        };
    String releaseReadinessStatus;
    if (total > 0 && completed == total && unresolved == 0) {
      releaseReadinessStatus = "提供準備完了";
    } else if (total > 0 && completed == total) {
      releaseReadinessStatus = "依存関係の解決待ち";
    } else {
      releaseReadinessStatus = "準備中";
    }
    return new FeatureDashboardEntry(
        feature.getId(),
        feature.getName(),
        feature.getStatus(),
        total,
        completed,
        inProgress,
        pending,
        valueRealizationStatus,
        null,
        releaseReadinessStatus,
        null,
        dependencies.size(),
        unresolved,
        feature.getUpdatedAt());
  }

  /** ダッシュボードのフィルタ条件（UC-BL-027）。nullの項目は条件なしを表す。 */
  public record FeatureDashboardFilter(
      @Nullable FeatureStatus status,
      @Nullable LocalDate updatedFrom,
      @Nullable LocalDate updatedTo) {

    /** 条件なしのフィルタ。 */
    public static FeatureDashboardFilter none() {
      return new FeatureDashboardFilter(null, null, null);
    }
  }

  /** ダッシュボード全体の集計データ。 */
  public record FeatureDashboardData(
      SnowflakeId scrumTeamId,
      int totalFeatureCount,
      int plannedFeatureCount,
      int inProgressFeatureCount,
      int doneFeatureCount,
      List<FeatureDashboardEntry> features) {}

  /** Feature単位の集計データ（INF-BL-22）。 */
  public record FeatureDashboardEntry(
      SnowflakeId featureId,
      String featureName,
      FeatureStatus status,
      int storyTotalCount,
      int storyCompletedCount,
      int storyInProgressCount,
      int storyPendingCount,
      String valueRealizationStatus,
      @Nullable Double valueRealizationScore,
      String releaseReadinessStatus,
      @Nullable Double releaseReadinessScore,
      int dependencyCount,
      int unresolvedDependencyCount,
      LocalDateTime updatedAt) {}
}
