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
import undecided.agiloom.releaseManagement.spi.ImprovementAction;
import undecided.agiloom.releaseManagement.spi.ImprovementActionStatus;

/**
 * 改善アクション（INF-AD-09）の Flyway マイグレーションスクリプトのテスト（UC-AD-019）。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * CHECK・DEFAULT・外部キーは実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （RetrospectiveMigrationTest と同じ方針）。ファイル名は spec792-task.md「Flyway」が指定する。関連レトロスペクティブは必須で、
 * 同じモジュール・同じスキーマの retrospectives を参照する FK を張る（docs/plans/issue-792-plan.md R3）。同一性はレトロスペクティブ
 * ごとのアクション名・担当者・期限の一意制約で守る（R7）。桁数は ImprovementAction の定数と比べ、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("改善アクションのマイグレーションスクリプトのテスト（UC-AD-019）")
class ImprovementActionMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final String CREATE_TABLE = "CREATE TABLE UNDECIDED_AG.IMPROVEMENT_ACTIONS (";

  /** spec792-task.md「Flyway」が指定するファイル名。 */
  private static final String EXPECTED_FILE_NAME =
      "V20261221100000__add_improvement_actions_table.sql";

  /** 既存の最大バージョン（V20261220100000__add_retrospectives_table.sql）。 */
  private static final long EXISTING_MAX_VERSION = 20261220100000L;

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  /** improvement_actions を作成するスクリプト。 */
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
        .as("improvement_actions を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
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
  @DisplayName("スクリプトのファイル名は spec792-task.md が指定する V20261221100000__add_improvement_actions_table.sql である")
  void scriptFileNameShouldBeSpecified() {
    assertThat(scriptResource.getFilename()).isEqualTo(EXPECTED_FILE_NAME);
  }

  @Test
  @DisplayName("スクリプトのバージョンは既存の最大（V20261220100000）より大きく、ag フォルダの他のスクリプトと重複しない")
  void migrationVersionShouldBeLaterThanExistingAndUnique() {
    long number = versionNumber(scriptResource);

    assertThat(number).isGreaterThan(EXISTING_MAX_VERSION);
    assertThat(
            Arrays.stream(resources)
                .filter(resource -> !resource.equals(scriptResource))
                .mapToLong(ImprovementActionMigrationTest::versionNumber))
        .allSatisfy(other -> assertThat(other).isNotEqualTo(number));
  }

  @Test
  @DisplayName("IDを主キー、レトロスペクティブIDをBIGINT NOT NULLで持つ（INF-AD-09 ID 必須、関連レトロスペクティブは必須、R3）")
  void shouldDefineIdAndRetrospectiveId() {
    assertThat(column("ID")).startsWith("BIGINT").contains("PRIMARY KEY");
    assertThat(column("RETROSPECTIVE_ID")).startsWith("BIGINT NOT NULL");
  }

  @Test
  @DisplayName("レトロスペクティブIDは同じスキーマのretrospectives(id)を参照する外部キーを持ち、それ以外のFKは張らない（R3）")
  void shouldReferenceRetrospectivesInSameSchemaOnly() {
    assertThat(table())
        .containsPattern("REFERENCES UNDECIDED_AG\\.RETROSPECTIVES ?\\( ?ID ?\\)")
        .containsOnlyOnce("REFERENCES")
        .doesNotContainPattern("REFERENCES UNDECIDED_(?!AG\\.RETROSPECTIVES)");
  }

  @Test
  @DisplayName("アクション名・内容・担当者は定数の最大文字数のVARCHAR NOT NULLで持ち、内容は1000文字（UC 制約1・制約2、R1・R2・R5、ADR-002）")
  void shouldDefineRequiredTextColumns() {
    assertThat(column("NAME"))
        .isEqualTo("VARCHAR(" + ImprovementAction.NAME_MAX_LENGTH + ") NOT NULL");
    assertThat(column("CONTENT"))
        .isEqualTo("VARCHAR(" + ImprovementAction.CONTENT_MAX_LENGTH + ") NOT NULL");
    assertThat(column("ASSIGNEE"))
        .isEqualTo("VARCHAR(" + ImprovementAction.ASSIGNEE_MAX_LENGTH + ") NOT NULL");
    assertThat(column("CONTENT")).isEqualTo("VARCHAR(1000) NOT NULL");
  }

  @Test
  @DisplayName("期限をDATE NOT NULLで持つ（BUC-AD-08 制約1、INF-AD-09 期限 必須、R4）")
  void shouldDefineDueDate() {
    assertThat(column("DUE_DATE")).isEqualTo("DATE NOT NULL");
  }

  @Test
  @DisplayName("レトロスペクティブID・アクション名・担当者・期限の組に一意制約（uk_improvement_actions_identity）を持つ（INF-AD-09 同一性、R7）")
  void shouldConstrainIdentityUnique() {
    assertThat(table())
        .containsPattern(
            "CONSTRAINT UK_IMPROVEMENT_ACTIONS_IDENTITY UNIQUE ?\\(\\s*RETROSPECTIVE_ID\\s*,"
                + "\\s*NAME\\s*,\\s*ASSIGNEE\\s*,\\s*DUE_DATE\\s*\\)");
  }

  @Test
  @DisplayName("状態はNOT NULLで、CHECK制約の値はImprovementActionStatusのコード値（4値）と一致する（INF-AD-09 状態、ADR-003、R8）")
  void shouldConstrainStatusToStatusCodes() {
    // 列定義に続けて CHECK を書くと、IN の値の区切りのカンマで列定義の取り出しが切れるため、前方一致で確かめる
    assertThat(column("STATUS"))
        .startsWith("VARCHAR(" + ImprovementAction.STATUS_MAX_LENGTH + ") NOT NULL");
    Matcher matcher = Pattern.compile("CHECK \\(\\s*STATUS IN \\(([^)]*)\\)").matcher(table());
    assertThat(matcher.find()).as("status の CHECK 制約がある").isTrue();
    List<String> codes =
        Arrays.stream(matcher.group(1).split(","))
            .map(code -> code.strip().replace("'", ""))
            .toList();

    assertThat(codes)
        .containsExactlyInAnyOrder(
            Arrays.stream(ImprovementActionStatus.values())
                .map(Enum::name)
                .toArray(String[]::new));
  }

  @Test
  @DisplayName("作成者をBIGINT NOT NULL、作成日時・更新日時をTIMESTAMP NOT NULLで持つ（INF-AD-09 作成者・作成日時 必須、R6・R10）")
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
}
