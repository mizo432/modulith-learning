package undecided.agiloom.qualityVerification.internal;

import com.github.mizo432.shared.logger.LogIdBasedLogger;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneUpdated;

/**
 * Definition of Done の更新履歴（情報一覧で INF-QL-01 の履歴管理要が Y）を、EVT-QL-002（{@link DefinitionOfDoneUpdated}）のイベント
 * 発行ログで残すためのリスナー。
 *
 * <p>Spring Modulith は、トランザクションに結び付いたリスナーがあるイベントだけをイベント発行ログ（event_publication）に保存する。
 * このリスナーがあることで、更新後の項目・更新者・更新日時を持つ EVT-QL-002 が更新のたびに発行ログへ保存され、専用の監査ログを持たずに
 * ロングタームイベントとして履歴が残る（AGENTS.md、docs/plans/issue-1034-plan.md D10）。受信時は、変更を記録したことをメッセージID付きの
 * INFO で出す。
 */
@Component
class DefinitionOfDoneChangeHistoryListener {

  private static final LogIdBasedLogger log =
      LogIdBasedLogger.getLogger(DefinitionOfDoneChangeHistoryListener.class);

  /** Definition of Done の変更を記録した（INFO）のメッセージID。 */
  private static final String CHANGE_RECORDED = "i.ag.ql.1001";

  @ApplicationModuleListener
  void on(DefinitionOfDoneUpdated event) {
    // MessageFormat が数値を桁区切りで整形しないよう、ID は文字列で渡す
    log.info(CHANGE_RECORDED, String.valueOf(event.definitionOfDoneId().value()), event.updatedAt());
  }
}
