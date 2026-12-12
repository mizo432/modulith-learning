package undecided.agiloom.outcomeAdaptation.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import undecided.agiloom.outcomeAdaptation.spi.ReviewAction;

/**
 * Review決定事項（INF-SR-08）と Reviewアクション（INF-SR-09）の Flyway マイグレーションスクリプトのテスト（UC-SR-012）。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * FK・DEFAULT は実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （BacklogCandidateMigrationTest と同じ方針）。スクリプトのファイル名は固定せず、sprint_review_decisions を作成するスクリプトを
 * ag フォルダから探す。
 */
@Tag("small")
@DisplayName("Review決定事項・Reviewアクションのマイグレーションスクリプトのテスト（UC-SR-012）")
class ReviewDecisionMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final String CREATE_DECISIONS = "CREATE TABLE UNDECIDED_AG.SPRINT_REVIEW_DECISIONS";
  private static final String CREATE_ACTIONS = "CREATE TABLE UNDECIDED_AG.SPRINT_REVIEW_ACTIONS";

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  /** 決定事項のテーブルを作成するスクリプト。 */
  private Resource scriptResource;

  /** 空白・改行を 1 つの空白にまとめ、大文字にそろえたスクリプト本文。 */
  private String script;

  @BeforeEach
  void setUp() throws IOException {
    resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
    List<Resource> candidates =
        Arrays.stream(resources)
            .filter(resource -> normalized(resource).contains(CREATE_DECISIONS))
            .toList();
    assertThat(candidates)
        .as("sprint_review_decisions を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    scriptResource = candidates.get(0);
    script = normalized(scriptResource);
  }

  private static String version(Resource resource) {
    String name = String.valueOf(resource.getFilename());
    return name.substring(0, name.indexOf("__"));
  }

  /** 指定した CREATE TABLE 文の本体（次の「);」まで）を返す。 */
  private String table(String createTable) {
    int start = script.indexOf(createTable);
    assertThat(start).as("%s がスクリプトにある", createTable.strip()).isNotNegative();
    return script.substring(start, script.indexOf(");", start));
  }

  /** CREATE TABLE 文のうち、指定した列の定義（列名の後ろから次のカンマまで）を返す。 */
  private String column(String createTable, String name) {
    Matcher matcher = Pattern.compile("(?<![A-Z_])" + name + " ([^,]*)").matcher(table(createTable));
    assertThat(matcher.find()).as("列 %s の定義がある", name).isTrue();
    return matcher.group(1).strip();
  }

  private static String normalized(Resource resource) {
    try {
      return resource
          .getContentAsString(StandardCharsets.UTF_8)
          .replaceAll("\\s+", " ")
          .toUpperCase(Locale.ROOT);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Test
  @DisplayName("スクリプトのバージョンは、ag フォルダの既存のスクリプトと重複しない（日時ベースのバージョン）")
  void migrationVersionShouldNotDuplicateExisting() {
    String version = version(scriptResource);

    assertThat(version).matches("V\\d{14}");
    assertThat(
            Arrays.stream(resources)
                .filter(resource -> version(resource).equals(version))
                .map(Resource::getFilename)
                .toList())
        .containsExactly(scriptResource.getFilename());
  }

  // ---- sprint_review_decisions（INF-SR-08） ----

  @Test
  @DisplayName("決定事項は主キーのIDと、Sprint Review IDをBIGINT NOT NULLで持つ（INF-SR-08 #1・#2）")
  void decisionsShouldDefineIdAndSprintReviewId() {
    assertThat(column(CREATE_DECISIONS, "ID")).startsWith("BIGINT").contains("PRIMARY KEY");
    assertThat(column(CREATE_DECISIONS, "SPRINT_REVIEW_ID")).isEqualTo("BIGINT NOT NULL");
  }

  @Test
  @DisplayName("決定事項と決定理由は上限を設けないTEXT NOT NULLで持つ（INF-SR-08 #3・#4 必須、制約1、計画R2・R3）")
  void decisionsShouldDefineDecisionAndReasonAsRequiredText() {
    assertThat(column(CREATE_DECISIONS, "DECISION")).isEqualTo("TEXT NOT NULL");
    assertThat(column(CREATE_DECISIONS, "REASON")).isEqualTo("TEXT NOT NULL");
  }

  @Test
  @DisplayName("議論内容は上限を設けないTEXTでNULLを許す（任意、計画R9）")
  void decisionsShouldDefineDiscussionAsNullableText() {
    assertThat(column(CREATE_DECISIONS, "DISCUSSION")).startsWith("TEXT").doesNotContain("NOT NULL");
  }

  @Test
  @DisplayName("記録者と記録日時をNOT NULLで持つ（INF-SR-08 #5）")
  void decisionsShouldDefineRecordedByAndRecordedAt() {
    assertThat(column(CREATE_DECISIONS, "RECORDED_BY")).isEqualTo("BIGINT NOT NULL");
    assertThat(column(CREATE_DECISIONS, "RECORDED_AT")).isEqualTo("TIMESTAMP NOT NULL");
  }

  @Test
  @DisplayName("楽観ロックのversion列をBIGINT NOT NULL DEFAULT 0で持つ（項目辞書の共通項目 version）")
  void decisionsShouldDefineVersionColumnInitializedToZero() {
    assertThat(column(CREATE_DECISIONS, "VERSION")).isEqualTo("BIGINT NOT NULL DEFAULT 0");
  }

  @Test
  @DisplayName("Sprint Review IDに一意制約を張らない（1つのReviewに複数の決定事項を記録できる、代替フロー2a）")
  void decisionsShouldNotConstrainSprintReviewIdUnique() {
    assertThat(table(CREATE_DECISIONS)).doesNotContainPattern("UNIQUE \\(\\s*SPRINT_REVIEW_ID\\s*\\)");
    assertThat(column(CREATE_DECISIONS, "SPRINT_REVIEW_ID")).doesNotContain("UNIQUE");
  }

  // ---- sprint_review_actions（INF-SR-09） ----

  @Test
  @DisplayName("継続確認事項は主キーのIDと、決定事項ID・Sprint Review IDをBIGINT NOT NULLで持つ（INF-SR-09 #1・#2）")
  void actionsShouldDefineIdAndParents() {
    assertThat(column(CREATE_ACTIONS, "ID")).startsWith("BIGINT").contains("PRIMARY KEY");
    assertThat(column(CREATE_ACTIONS, "DECISION_ID")).isEqualTo("BIGINT NOT NULL");
    assertThat(column(CREATE_ACTIONS, "SPRINT_REVIEW_ID")).isEqualTo("BIGINT NOT NULL");
  }

  @Test
  @DisplayName("確認事項は上限を設けないTEXT NOT NULLで持つ（INF-SR-09 #3 必須）")
  void actionsShouldDefineContentAsRequiredText() {
    assertThat(column(CREATE_ACTIONS, "CONTENT")).isEqualTo("TEXT NOT NULL");
  }

  @Test
  @DisplayName("担当者は最大文字数（ReviewAction.ASSIGNEE_MAX_LENGTH）のVARCHARでNULLを許す（基本フロー5 任意、計画R4・R5、ADR-002）")
  void actionsShouldDefineAssigneeAsNullableVarchar() {
    assertThat(column(CREATE_ACTIONS, "ASSIGNEE"))
        .isEqualTo("VARCHAR(" + ReviewAction.ASSIGNEE_MAX_LENGTH + ")");
  }

  @Test
  @DisplayName("期限はDATEでNULLを許す（基本フロー5 任意、計画R4・R6）")
  void actionsShouldDefineDueDateAsNullableDate() {
    assertThat(column(CREATE_ACTIONS, "DUE_DATE")).isEqualTo("DATE");
  }

  @Test
  @DisplayName("入力した順を保つ順序列をINTEGER NOT NULLで持つ（基本フロー4）")
  void actionsShouldDefineOrderColumn() {
    assertThat(column(CREATE_ACTIONS, "ACTION_ORDER")).isEqualTo("INTEGER NOT NULL");
  }

  @Test
  @DisplayName("作成日時をTIMESTAMP NOT NULLで持つ（INF-SR-09 #7）")
  void actionsShouldDefineCreatedAt() {
    assertThat(column(CREATE_ACTIONS, "CREATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
  }

  @Test
  @DisplayName("値の集合が定義されていない状態の列は持たない（INF-SR-09 #6、計画R7・ADR-003）")
  void actionsShouldNotDefineStatusColumn() {
    assertThat(table(CREATE_ACTIONS)).doesNotContainPattern("(?<![A-Z_])STATUS ");
  }

  // ---- FK（モジュール内に閉じる） ----

  @Test
  @DisplayName("決定事項は同じスキーマのsprint_reviewsを、継続確認事項は同じスキーマのsprint_review_decisionsを参照する（モジュール内に閉じたFK）")
  void shouldReferenceParentsInSameSchema() {
    assertThat(table(CREATE_DECISIONS))
        .contains("FOREIGN KEY (SPRINT_REVIEW_ID) REFERENCES UNDECIDED_AG.SPRINT_REVIEWS (ID)");
    assertThat(table(CREATE_ACTIONS))
        .contains("FOREIGN KEY (DECISION_ID) REFERENCES UNDECIDED_AG.SPRINT_REVIEW_DECISIONS (ID)");
  }

  @Test
  @DisplayName("FKは同じスキーマ（undecided_ag）の表だけを参照し、他スキーマ・他モジュールの表は参照しない")
  void shouldReferenceOnlyOwnModuleTables() {
    Matcher matcher = Pattern.compile("REFERENCES ([A-Z_.]+)").matcher(script);
    List<String> referenced = matcher.results().map(result -> result.group(1)).toList();

    assertThat(referenced)
        .isNotEmpty()
        .contains("UNDECIDED_AG.SPRINT_REVIEWS", "UNDECIDED_AG.SPRINT_REVIEW_DECISIONS")
        .allMatch(table -> table.startsWith("UNDECIDED_AG."));
  }
}
