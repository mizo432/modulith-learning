package undecided.agiloom.productDiscovery.spi;

/**
 * 課題の状態（新規／調査中／解決／保留）。
 *
 * <p>遷移はステートマシン図_課題に従います。新規→調査中、調査中→解決／保留のほか、同じ状態のまま内容だけを更新することを許します。
 * 解決・保留は終端状態で、以降の遷移はありません。
 */
public enum IssueStatus {
  NEW,
  INVESTIGATING,
  RESOLVED,
  ON_HOLD;

  /** 終端状態（解決・保留）かどうかを返します。 */
  public boolean isTerminal() {
    return this == RESOLVED || this == ON_HOLD;
  }

  /** この状態から指定の状態へ遷移できるかどうかを返します。 */
  public boolean canTransitionTo(IssueStatus next) {
    return switch (this) {
      case NEW -> next == NEW || next == INVESTIGATING;
      case INVESTIGATING -> next == INVESTIGATING || next == RESOLVED || next == ON_HOLD;
      case RESOLVED, ON_HOLD -> false;
    };
  }
}
