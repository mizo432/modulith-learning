package undecided.agiloom.productDiscovery.spi;

/**
 * 仮説の状態（未検証／検証中／支持／反証）。
 *
 * <p>遷移はステートマシン図_仮説に従います。未検証→検証中、検証中→支持／反証のほか、同じ状態のまま内容だけを更新することを許します。
 * 支持・反証は終端状態で、以降の遷移はありません。
 */
public enum HypothesisStatus {
  UNVERIFIED,
  VERIFYING,
  SUPPORTED,
  REFUTED;

  /** 終端状態（支持・反証）かどうかを返します。 */
  public boolean isTerminal() {
    return this == SUPPORTED || this == REFUTED;
  }

  /** この状態から指定の状態へ遷移できるかどうかを返します。 */
  public boolean canTransitionTo(HypothesisStatus next) {
    return switch (this) {
      case UNVERIFIED -> next == UNVERIFIED || next == VERIFYING;
      case VERIFYING -> next == VERIFYING || next == SUPPORTED || next == REFUTED;
      case SUPPORTED, REFUTED -> false;
    };
  }
}
