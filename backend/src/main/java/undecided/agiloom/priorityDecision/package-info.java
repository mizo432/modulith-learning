/**
 * 優先順位決定（AG-03。評価基準を起点に、Product Backlog の優先順位付けに使う情報を扱う）のモジュール。
 *
 * <p>他モジュールが管理する情報は直接参照せず、spi に置くポートで照会し、実装は情報を管理するモジュールの側に置く。
 *
 * <ul>
 *   <li>プロダクト・スクラムチーム（productDiscovery）: 操作者の役割の判定
 *   <li>要求項目＝バックログアイテム（requirementBacklog）: 評価・分類の対象の存在と所属チームの照会
 * </ul>
 */
@ApplicationModule(type = Type.OPEN)
@NullMarked
package undecided.agiloom.priorityDecision;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
import org.springframework.modulith.ApplicationModule.Type;
