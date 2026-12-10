package undecided.agiloom.sprintExecution.internal.domain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.agiloom.sprintExecution.spi.DependencyType;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 依存関係の循環判定（BR-SP-03「依存関係の循環禁止」、UC-SP-012 制約1）。
 *
 * <p>順序を持つ種類を「先行 → 後続」の有向辺に正規化して閉路を判定する。
 *
 * <ul>
 *   <li>BLOCKS: 依存元が依存先をブロックする（依存元 → 依存先）
 *   <li>REQUIRES: 依存元が依存先を必要とする（依存先 → 依存元）
 *   <li>RELATES_TO: 順序を持たないため判定の対象外
 * </ul>
 */
public final class DependencyCycleDetector {

  private DependencyCycleDetector() {}

  /**
   * 既存の依存関係に新しい依存関係を加えたときに循環するかを返す。
   *
   * @param existing 既存の（未削除の）依存関係
   * @param sourceItemId 追加する依存関係の依存元
   * @param targetItemId 追加する依存関係の依存先
   * @param dependencyType 追加する依存関係の種類
   * @return 循環する場合 true
   */
  public static boolean createsCycle(
      Collection<Dependency> existing,
      SnowflakeId sourceItemId,
      SnowflakeId targetItemId,
      DependencyType dependencyType) {
    Edge added = Edge.of(sourceItemId, targetItemId, dependencyType);
    if (added == null) {
      return false;
    }
    Map<SnowflakeId, List<SnowflakeId>> successors = new HashMap<>();
    for (Dependency dependency : existing) {
      Edge edge =
          Edge.of(
              dependency.getSourceItemId(),
              dependency.getTargetItemId(),
              dependency.getDependencyType());
      if (edge != null) {
        successors.computeIfAbsent(edge.from(), key -> new ArrayList<>()).add(edge.to());
      }
    }
    // 追加する辺 from → to が閉路を作るのは、to から from へ既存の辺で到達できる場合
    return reachable(successors, added.to(), added.from());
  }

  private static boolean reachable(
      Map<SnowflakeId, List<SnowflakeId>> successors, SnowflakeId start, SnowflakeId goal) {
    Set<SnowflakeId> visited = new HashSet<>();
    Deque<SnowflakeId> queue = new ArrayDeque<>();
    queue.add(start);
    while (!queue.isEmpty()) {
      SnowflakeId current = queue.poll();
      if (current.equals(goal)) {
        return true;
      }
      if (visited.add(current)) {
        queue.addAll(successors.getOrDefault(current, List.of()));
      }
    }
    return false;
  }

  /** 先行 → 後続の有向辺。 */
  private record Edge(SnowflakeId from, SnowflakeId to) {

    static @Nullable Edge of(SnowflakeId source, SnowflakeId target, DependencyType type) {
      return switch (type) {
        case BLOCKS -> new Edge(source, target);
        case REQUIRES -> new Edge(target, source);
        case RELATES_TO -> null;
      };
    }
  }
}
