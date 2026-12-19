/**
 * 品質検証（AG-05。Definition of Done を起点に、インクリメントの品質の確認に使う情報を扱う）のモジュール。
 *
 * <p>他モジュールが管理する情報は直接参照せず、spi に置くポートで照会し、実装は情報を管理するモジュールの側に置く。
 *
 * <ul>
 *   <li>スクラムチーム（productDiscovery）: 操作者の役割の判定
 * </ul>
 */
@ApplicationModule(type = Type.OPEN)
@NullMarked
package undecided.agiloom.qualityVerification;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
import org.springframework.modulith.ApplicationModule.Type;
