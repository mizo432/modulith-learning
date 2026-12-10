package undecided.agiloom.sprintExecution.internal.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.agiloom.sprintExecution.spi.DependencyType;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@DisplayName("依存関係の循環判定のテスト（BR-SP-03、UC-SP-012 制約1）")
class DependencyCycleDetectorTest {

  private static final SnowflakeId A = SnowflakeId.of(1L);
  private static final SnowflakeId B = SnowflakeId.of(2L);
  private static final SnowflakeId C = SnowflakeId.of(3L);
  private static final SnowflakeId D = SnowflakeId.of(4L);
  private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 10, 9, 0);

  private long nextId = 100L;

  private Dependency dep(SnowflakeId source, SnowflakeId target, DependencyType type) {
    return Dependency.create(SnowflakeId.of(nextId++), source, target, type, null, NOW, NOW, null);
  }

  @Test
  @DisplayName("既存の依存関係が無いとき、循環しない")
  void noExisting() {
    assertThat(DependencyCycleDetector.createsCycle(List.of(), A, B, DependencyType.BLOCKS))
        .isFalse();
  }

  @Test
  @DisplayName("A BLOCKS B があるとき、B BLOCKS A は直接の循環になる")
  void directCycleWithBlocks() {
    List<Dependency> existing = List.of(dep(A, B, DependencyType.BLOCKS));

    assertThat(DependencyCycleDetector.createsCycle(existing, B, A, DependencyType.BLOCKS))
        .isTrue();
  }

  @Test
  @DisplayName("A REQUIRES B があるとき、B REQUIRES A は直接の循環になる")
  void directCycleWithRequires() {
    List<Dependency> existing = List.of(dep(A, B, DependencyType.REQUIRES));

    assertThat(DependencyCycleDetector.createsCycle(existing, B, A, DependencyType.REQUIRES))
        .isTrue();
  }

  @Test
  @DisplayName("A BLOCKS B（A が先行）があるとき、A REQUIRES B（B が先行）は向きが逆なので循環になる")
  void blocksAndRequiresAreNormalized() {
    List<Dependency> existing = List.of(dep(A, B, DependencyType.BLOCKS));

    assertThat(DependencyCycleDetector.createsCycle(existing, A, B, DependencyType.REQUIRES))
        .isTrue();
  }

  @Test
  @DisplayName("A BLOCKS B があるとき、B REQUIRES A（A が先行）は同じ向きなので循環しない")
  void sameDirectionIsNotCycle() {
    List<Dependency> existing = List.of(dep(A, B, DependencyType.BLOCKS));

    assertThat(DependencyCycleDetector.createsCycle(existing, B, A, DependencyType.REQUIRES))
        .isFalse();
  }

  @Test
  @DisplayName("A→B→C の連鎖があるとき、C BLOCKS A は間接の循環になる")
  void indirectCycle() {
    List<Dependency> existing =
        List.of(dep(A, B, DependencyType.BLOCKS), dep(C, B, DependencyType.REQUIRES));

    assertThat(DependencyCycleDetector.createsCycle(existing, C, A, DependencyType.BLOCKS))
        .isTrue();
  }

  @Test
  @DisplayName("A→B→C の連鎖があるとき、A BLOCKS C や D BLOCKS A は循環しない")
  void notCycle() {
    List<Dependency> existing =
        List.of(dep(A, B, DependencyType.BLOCKS), dep(B, C, DependencyType.BLOCKS));

    assertThat(DependencyCycleDetector.createsCycle(existing, A, C, DependencyType.BLOCKS))
        .isFalse();
    assertThat(DependencyCycleDetector.createsCycle(existing, D, A, DependencyType.BLOCKS))
        .isFalse();
  }

  @Test
  @DisplayName("RELATES_TO は順序を持たないため、追加しても既存にあっても循環判定の対象外")
  void relatesToIsIgnored() {
    List<Dependency> existing =
        List.of(dep(A, B, DependencyType.BLOCKS), dep(B, A, DependencyType.RELATES_TO));

    assertThat(DependencyCycleDetector.createsCycle(existing, B, A, DependencyType.RELATES_TO))
        .isFalse();
    assertThat(
            DependencyCycleDetector.createsCycle(
                List.of(dep(B, C, DependencyType.RELATES_TO)), C, B, DependencyType.BLOCKS))
        .isFalse();
  }

  @Test
  @DisplayName("自分自身への順序付き依存は循環とみなす")
  void selfReference() {
    assertThat(DependencyCycleDetector.createsCycle(List.of(), A, A, DependencyType.BLOCKS))
        .isTrue();
  }
}
