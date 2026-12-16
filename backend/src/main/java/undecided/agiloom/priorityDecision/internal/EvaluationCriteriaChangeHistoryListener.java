package undecided.agiloom.priorityDecision.internal;

import com.github.mizo432.shared.logger.LogIdBasedLogger;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteriaUpdated;

/**
 * 評価基準の変更履歴（UC-PR-002 制約2「変更理由・日時を記録する」）を、EVT-PR-002（{@link EvaluationCriteriaUpdated}）の
 * イベント発行ログで残すためのリスナー。
 *
 * <p>Spring Modulith は、トランザクションに結び付いたリスナーがあるイベントだけをイベント発行ログ（event_publication）に保存する。
 * このリスナーがあることで、変更理由と更新日時を持つ EVT-PR-002 が更新のたびに発行ログへ保存され、専用の監査ログを持たずに
 * ロングタームイベントとして変更履歴が残る（AGENTS.md、docs/plans/issue-1017-plan.md D6）。受信時は、変更を記録したことを
 * メッセージID付きの INFO で出す。
 */
@Component
class EvaluationCriteriaChangeHistoryListener {

  private static final LogIdBasedLogger log =
      LogIdBasedLogger.getLogger(EvaluationCriteriaChangeHistoryListener.class);

  /** 評価基準の変更を記録した（INFO）のメッセージID。 */
  private static final String CHANGE_RECORDED = "i.ag.pr.1001";

  @ApplicationModuleListener
  void on(EvaluationCriteriaUpdated event) {
    // MessageFormat が数値を桁区切りで整形しないよう、ID は文字列で渡す
    log.info(CHANGE_RECORDED, String.valueOf(event.criteriaId().value()), event.updatedAt());
  }
}
