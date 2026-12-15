package undecided.agiloom.releaseManagement.internal;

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
import undecided.agiloom.releaseManagement.spi.Retrospective;
import undecided.agiloom.releaseManagement.spi.RetrospectiveStatus;

/**
 * レトロスペクティブ（INF-AD-08）の Flyway マイグレーションスクリプトのテスト（UC-AD-017）。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * CHECK・DEFAULT・一意制約は実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （ReleaseFeedbackMigrationTest と同じ方針）。ファイル名は spec790-task.md「Flyway」が指定する。対象スプリントは別モジュール
 * （sprintExecution）のテーブルのため FK を張らない（docs/plans/issue-790-plan.md R10）。改善アクション（INF-AD-09）のテーブルは
 * UC-AD-019 の範囲のため作らない（R2）。桁数・下限は Retrospective の定数と比べ、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("レトロスペクティブのマイグレーションスクリプトのテスト（UC-AD-017）")
class RetrospectiveMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final String CREATE_TABLE = "CREATE TABLE UNDECIDED_AG.RETROSPECTIVES (";

  /** spec790-task.md「Flyway」が指定するファイル名。 */
  private static final String EXPECTED_FILE_NAME = "V20261220100000__add_retrospectives_table.sql";

  /** 既存の最大バージョン（V20261219100000__add_feedbacks_table.sql）。 */
  private static final long EXISTING_MAX_VERSION = 20261219100000L;

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  /** retrospectives を作成するスクリプト。 */
  private Resource scriptResource;

  /** 空白・改行を 1 つの空白にまとめ、大文字にそろえたスクリプト本文。 */
  private String script;

  @BeforeEach
  void setUp() throws IOException {
    resources = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
    List<Resource> candidates =
        Arrays.stream(resources)
            .filter(resource -> normalized(resource).contains(CREATE_TABLE))
            .toList();
    assertThat(candidates)
        .as("retrospectives を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    scriptResource = candidates.get(0);
    script = normalized(scriptResource);
  }

  private static long versionNumber(Resource resource) {
    String name = String.valueOf(resource.getFilename());
    return Long.parseLong(name.substring(1, name.indexOf("__")));
  }

  /** CREATE TABLE 文の本体（次の「);」まで）を返す。 */
  private String table() {
    int start = script.indexOf(CREATE_TABLE);
    return script.substring(start, script.indexOf(");", start));
  }

  /** CREATE TABLE 文のうち、指定した列の定義（列名の後ろから次のカンマまで）を返す。 */
  private String column(String name) {
    Matcher matcher = Pattern.compile("(?<![A-Z_])" + name + " ([^,]*)").matcher(table());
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
  @DisplayName("スクリプトのファイル名は spec790-task.md が指定する V20261220100000__add_retrospectives_table.sql である")
  void scriptFileNameShouldBeSpecified() {
    assertThat(scriptResource.getFilename()).isEqualTo(EXPECTED_FILE_NAME);
  }

  @Test
  @DisplayName("スクリプトのバージョンは既存の最大（V20261219100000）より大きく、ag フォルダの他のスクリプトと重複しない")
  void migrationVersionShouldBeLaterThanExistingAndUnique() {
    long number = versionNumber(scriptResource);

    assertThat(number).isGreaterThan(EXISTING_MAX_VERSION);
    assertThat(
            Arrays.stream(resources)
                .filter(resource -> !resource.equals(scriptResource))
                .mapToLong(RetrospectiveMigrationTest::versionNumber))
        .allSatisfy(other -> assertThat(other).isNotEqualTo(number));
  }

  @Test
  @DisplayName("IDを主キー、スプリントIDをBIGINT NOT NULLで持つ（INF-AD-08 ID・対象Sprint 必須、R10）")
  void shouldDefineIdAndSprintId() {
    assertThat(column("ID")).startsWith("BIGINT").contains("PRIMARY KEY");
    assertThat(column("SPRINT_ID")).startsWith("BIGINT NOT NULL");
  }

  @Test
  @DisplayName("スプリントIDに一意制約（uk_retrospectives_sprint）を持つ（INF-AD-08 単一性: 1つのSprintに1つ）")
  void shouldConstrainSprintIdUnique() {
    assertThat(table())
        .containsPattern("CONSTRAINT UK_RETROSPECTIVES_SPRINT UNIQUE ?\\(\\s*SPRINT_ID\\s*\\)");
  }

  @Test
  @DisplayName("外部キーを張らない（sprints は別モジュールのテーブル、R10）")
  void shouldNotDefineForeignKeys() {
    assertThat(table()).doesNotContain("REFERENCES").doesNotContain("FOREIGN KEY");
  }

  @Test
  @DisplayName("開催日時をTIMESTAMP NOT NULLで持つ（INF-AD-08 開催日時 必須、R5）")
  void shouldDefineHeldAt() {
    assertThat(column("HELD_AT")).isEqualTo("TIMESTAMP NOT NULL");
  }

  @Test
  @DisplayName("Keep・Problem・Tryは定数の最大文字数（2000）のVARCHARでNULLを許す（UC 制約2、INF-AD-08 任意、R1、ADR-002）")
  void shouldDefineReflectionColumns() {
    assertThat(column("KEEP_ITEM")).isEqualTo("VARCHAR(" + Retrospective.KEEP_MAX_LENGTH + ")");
    assertThat(column("PROBLEM_ITEM"))
        .isEqualTo("VARCHAR(" + Retrospective.PROBLEM_MAX_LENGTH + ")");
    assertThat(column("TRY_ITEM")).isEqualTo("VARCHAR(" + Retrospective.TRY_MAX_LENGTH + ")");
    assertThat(column("KEEP_ITEM")).isEqualTo("VARCHAR(2000)");
  }

  @Test
  @DisplayName("参加者数はNULLを許すINTEGERで、下限は定数のCHECK制約を持つ（INF-AD-08 参加者数 任意）")
  void shouldDefineParticipantCount() {
    assertThat(column("PARTICIPANT_COUNT")).startsWith("INTEGER").doesNotContain("NOT NULL");
    assertThat(table())
        .containsPattern(
            "CHECK \\(\\s*PARTICIPANT_COUNT >= " + Retrospective.PARTICIPANT_COUNT_MIN + "\\s*\\)");
  }

  @Test
  @DisplayName("状態はNOT NULLで、CHECK制約の値はRetrospectiveStatusのコード値（2値）と一致する（INF-AD-08 状態、ADR-003、R3）")
  void shouldConstrainStatusToStatusCodes() {
    // 列定義に続けて CHECK を書くと、IN の値の区切りのカンマで列定義の取り出しが切れるため、前方一致で確かめる
    assertThat(column("STATUS"))
        .startsWith("VARCHAR(" + Retrospective.STATUS_MAX_LENGTH + ") NOT NULL");
    Matcher matcher = Pattern.compile("CHECK \\(\\s*STATUS IN \\(([^)]*)\\)").matcher(table());
    assertThat(matcher.find()).as("status の CHECK 制約がある").isTrue();
    List<String> codes =
        Arrays.stream(matcher.group(1).split(","))
            .map(code -> code.strip().replace("'", ""))
            .toList();

    assertThat(codes)
        .containsExactlyInAnyOrder(
            Arrays.stream(RetrospectiveStatus.values()).map(Enum::name).toArray(String[]::new));
  }

  @Test
  @DisplayName("作成者をBIGINT NOT NULL、作成日時・更新日時をTIMESTAMP NOT NULLで持つ（INF-AD-08 作成者・作成日時 必須、R6・R9）")
  void shouldDefineAuditColumns() {
    assertThat(column("CREATED_BY")).isEqualTo("BIGINT NOT NULL");
    assertThat(column("CREATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
    assertThat(column("UPDATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
  }

  @Test
  @DisplayName("楽観ロックのversion列をBIGINT NOT NULL DEFAULT 0で持つ")
  void shouldDefineVersionColumnInitializedToZero() {
    assertThat(column("VERSION")).isEqualTo("BIGINT NOT NULL DEFAULT 0");
  }

  @Test
  @DisplayName("改善アクション（INF-AD-09）のテーブルを作らない（UC-AD-019 の範囲、R2）")
  void shouldNotCreateImprovementActionTable() {
    assertThat(script).containsOnlyOnce("CREATE TABLE");
  }
}
