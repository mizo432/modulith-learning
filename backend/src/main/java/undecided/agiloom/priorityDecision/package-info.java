/**
 * 優先順位決定（AG-03。評価基準を起点に、Product Backlog の優先順位付けに使う情報を扱う）のモジュール。
 *
 * <p>他モジュールが管理する情報は直接参照せず、spi に置くポートで照会し、実装は情報を管理するモジュールの側に置く。照会の用途と、
 * それを使う UC は各ポートのメソッドに書く。
 *
 * <ul>
 *   <li>プロダクト・スクラムチーム（productDiscovery）: {@code PriorityDecisionRoleCheck}、{@code PriorityDecisionScrumTeamQuery}
 *   <li>要求項目＝バックログアイテム（requirementBacklog）: {@code PriorityDecisionBacklogItemQuery}
 * </ul>
 */
@ApplicationModule(type = Type.OPEN)
@NullMarked
package undecided.agiloom.priorityDecision;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
import org.springframework.modulith.ApplicationModule.Type;
