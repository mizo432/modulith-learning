/**
 * リリース管理（AG-06 成果適応の AD 系 UC。リリース計画を起点に、それに関連付く情報を扱う）のモジュール。
 *
 * <p>Sprint Review（outcomeAdaptation）とは別のサブドメインとして扱う。プロダクト・スクラムチームは productDiscovery の
 * 管理対象のため直接参照せず、spi のポート（{@link undecided.agiloom.releaseManagement.spi.ReleasePlanningRoleCheck}）を
 * 経由する。
 */
@ApplicationModule(type = Type.OPEN)
@NullMarked
package undecided.agiloom.releaseManagement;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
import org.springframework.modulith.ApplicationModule.Type;
