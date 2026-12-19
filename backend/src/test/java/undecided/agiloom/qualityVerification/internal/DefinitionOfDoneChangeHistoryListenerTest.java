package undecided.agiloom.qualityVerification.internal;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDoneUpdated;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Definition of Done の変更履歴リスナーの単体テスト（UC-QL-002、INF-QL-01 履歴管理要、docs/plans/issue-1034-plan.md D10）。
 *
 * <p>変更履歴そのものはイベント発行ログに残ることを UpdateDefinitionOfDoneMediumTest で確かめる。このリスナーは commit の後に非同期で
 * 動くため、ロールバックする medium テストでは受信の処理が動かない。ここでは受信したときに、登録済みのメッセージID 付きの INFO を 1 件
 * 出すことを確かめる（#1017 の EvaluationCriteriaChangeHistoryListenerTest と同じ方法）。
 */
@Tag("small")
@DisplayName("Definition of Doneの変更履歴リスナーの単体テスト（UC-QL-002）")
class DefinitionOfDoneChangeHistoryListenerTest {

  private Logger logger;
  private ListAppender<ILoggingEvent> appender;

  @BeforeEach
  void setUp() {
    logger = (Logger) LoggerFactory.getLogger(DefinitionOfDoneChangeHistoryListener.class);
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
  @DisplayName("EVT-QL-002を受信したとき、DoDのIDと更新日時を含むメッセージID付きのINFOを1件出す")
  void shouldLogChangeRecorded() {
    DefinitionOfDoneUpdated event =
        new DefinitionOfDoneUpdated(
            SnowflakeId.of(9101L),
            SnowflakeId.of(2001L),
            List.of("結合テスト合格", "コードレビュー済み"),
            SnowflakeId.of(8001L),
            LocalDateTime.of(2026, 12, 20, 15, 45));

    new DefinitionOfDoneChangeHistoryListener().on(event);

    assertThat(appender.list).hasSize(1);
    ILoggingEvent logged = appender.list.get(0);
    assertThat(logged.getLevel()).isEqualTo(Level.INFO);
    assertThat(logged.getFormattedMessage())
        .contains("i.ag.ql.1001")
        .contains("9101")
        .contains("2026-12-20T15:45")
        .doesNotContain("UNDEFINED-MESSAGE");
  }
}
