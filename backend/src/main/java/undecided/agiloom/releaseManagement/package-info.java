/**
 * リリース管理（AG-06 成果適応の AD 系 UC。リリース計画を起点に、それに関連付く情報を扱う）のモジュール。
 *
 * <p>Sprint Review（outcomeAdaptation）とは別のサブドメインとして扱う。他モジュールが管理する情報（プロダクト・スクラムチーム
 * など）は直接参照せず、spi に置くポート（例: {@link undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck}）で
 * 照会し、実装は情報を管理するモジュールの側に置く。
 */
@ApplicationModule(type = Type.OPEN)
@NullMarked
package undecided.agiloom.releaseManagement;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
import org.springframework.modulith.ApplicationModule.Type;
