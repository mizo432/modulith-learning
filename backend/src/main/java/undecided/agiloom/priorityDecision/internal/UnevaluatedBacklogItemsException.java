package undecided.agiloom.priorityDecision.internal;

import java.util.List;

/**
 * 優先順位を計算するチームに評価が未完了の要求項目がある場合にスローされる例外（UC-PR-008 代替フロー3a）。プレゼンテーション層で
 * HTTP 409（w.ag.pr.2010）に変換し、未評価の要求項目の一覧を応答に含める（docs/plans/issue-1023-plan.md D8）。
 *
 * <p>評価基準が定義済み（2003、{@link IllegalStateException}）の 409 と区別するため、専用の例外にする。
 */
class UnevaluatedBacklogItemsException extends RuntimeException {

  private final List<UnevaluatedBacklogItem> unevaluatedItems;

  UnevaluatedBacklogItemsException(List<UnevaluatedBacklogItem> unevaluatedItems) {
    super("Evaluation is not completed for " + unevaluatedItems.size() + " backlog item(s)");
    this.unevaluatedItems = List.copyOf(unevaluatedItems);
  }

  /** 評価が未完了の要求項目（計算対象の要求項目の ID の昇順）。 */
  List<UnevaluatedBacklogItem> getUnevaluatedItems() {
    return unevaluatedItems;
  }
}
