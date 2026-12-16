package undecided.agiloom.priorityDecision.internal;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import undecided.agiloom.priorityDecision.spi.EvaluationCriteriaUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 評価基準の変更履歴リスナーの単体テスト（UC-PR-002 制約2）。
 *
 * <p>変更履歴そのものはイベント発行ログに残ることを UpdateEvaluationCriteriaMediumTest で確かめる。このリスナーは commit の後に
 * 非同期で動くため、ロールバックする medium テストでは受信の処理が動かない。ここでは受信したときに、登録済みのメッセージID 付きの
 * INFO を 1 件出すことを確かめる。
 */
@Tag("small")
@DisplayName("評価基準の変更履歴リスナーの単体テスト（UC-PR-002）")
class EvaluationCriteriaChangeHistoryListenerTest {

  private Logger logger;
  private ListAppender<ILoggingEvent> appender;

  @BeforeEach
  void setUp() {
    logger = (Logger) LoggerFactory.getLogger(EvaluationCriteriaChangeHistoryListener.class);
    appender = new ListAppender<>();
    appender.start();
    logger.addAppender(appender);
    logger.setLevel(Level.DEBUG);
  }

  @AfterEach
  void tearDown() {
    logger.detachAppender(appender);
    logger.setLevel(null);
  }

  @Test
  @DisplayName("EVT-PR-002を受信したとき、評価基準IDと更新日時を含み、変更理由を含まないメッセージID付きのINFOを1件出す")
  void shouldLogChangeRecorded() {
    String reason = "リスクの比重を下げ、コストを重視する";
    EvaluationCriteriaUpdated event =
        new EvaluationCriteriaUpdated(
            SnowflakeId.of(9101L),
            SnowflakeId.of(1001L),
            SnowflakeId.of(8002L),
            LocalDateTime.of(2026, 12, 20, 15, 45),
            reason);

    new EvaluationCriteriaChangeHistoryListener().on(event);

    assertThat(appender.list).hasSize(1);
    ILoggingEvent logged = appender.list.get(0);
    assertThat(logged.getLevel()).isEqualTo(Level.INFO);
    assertThat(logged.getFormattedMessage())
        .contains("i.ag.pr.1001")
        .contains("9101")
        .contains("2026-12-20T15:45")
        .doesNotContain("UNDEFINED-MESSAGE")
        .doesNotContain(reason);
  }
}
