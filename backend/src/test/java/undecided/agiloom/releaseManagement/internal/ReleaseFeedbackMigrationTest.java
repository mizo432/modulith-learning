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
import undecided.agiloom.releaseManagement.spi.Feedback;
import undecided.agiloom.releaseManagement.spi.FeedbackStatus;

/**
 * フィードバック（INF-AD-07）の Flyway マイグレーションスクリプトのテスト（UC-AD-015）。
 *
 * <p>テストプロファイル（application-test.yml）は Hibernate の create-drop でスキーマを生成するため、Flyway の DDL にだけある
 * CHECK・DEFAULT・FK は実行時の DB に現れない。そのため、クラスパス上のマイグレーションスクリプトの内容で検証する
 * （HypothesisVerificationMigrationTest と同じ方針）。requirementBacklog の既存テーブル feedbacks と衝突しないよう、テーブルは
 * release_feedbacks とする（docs/plans/issue-788-plan.md F6）。ファイル名は spec788-task.md「Flyway」が指定する。桁数は Feedback
 * の定数と比べ、数値を直書きしない（ADR-002）。
 */
@Tag("small")
@DisplayName("フィードバックのマイグレーションスクリプトのテスト（UC-AD-015）")
class ReleaseFeedbackMigrationTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final String CREATE_TABLE = "CREATE TABLE UNDECIDED_AG.RELEASE_FEEDBACKS (";

  /** spec788-task.md「Flyway」が指定するファイル名。 */
  private static final String EXPECTED_FILE_NAME = "V20261219100000__add_feedbacks_table.sql";

  /** 既存の最大バージョン（V20261218100000__add_hypothesis_verifications_table.sql）。 */
  private static final long EXISTING_MAX_VERSION = 20261218100000L;

  /** ag フォルダのマイグレーションスクリプト。 */
  private Resource[] resources;

  /** release_feedbacks を作成するスクリプト。 */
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
        .as("release_feedbacks を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    scriptResource = candidates.get(0);
    script = normalized(scriptResource);
  }

  private static String version(Resource resource) {
    String name = String.valueOf(resource.getFilename());
    return name.substring(0, name.indexOf("__"));
  }

  private static long versionNumber(Resource resource) {
    return Long.parseLong(version(resource).substring(1));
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
  @DisplayName("スクリプトのファイル名は spec788-task.md が指定する V20261219100000__add_feedbacks_table.sql である")
  void scriptFileNameShouldBeSpecified() {
    assertThat(scriptResource.getFilename()).isEqualTo(EXPECTED_FILE_NAME);
  }

  @Test
  @DisplayName("スクリプトのバージョンは既存の最大（V20261218100000）より大きく、ag フォルダの他のスクリプトと重複しない")
  void migrationVersionShouldBeLaterThanExistingAndUnique() {
    long number = versionNumber(scriptResource);

    assertThat(number).isGreaterThan(EXISTING_MAX_VERSION);
    assertThat(
            Arrays.stream(resources)
                .filter(resource -> !resource.equals(scriptResource))
                .mapToLong(ReleaseFeedbackMigrationTest::versionNumber))
        .allSatisfy(other -> assertThat(other).isNotEqualTo(number));
  }

  @Test
  @DisplayName("IDを主キー、リリース計画IDをBIGINT NOT NULLで持つ（INF-AD-07 ID、INF-AD-01 と多対1）")
  void shouldDefineIdAndReleasePlanId() {
    assertThat(column("ID")).startsWith("BIGINT").contains("PRIMARY KEY");
    assertThat(column("RELEASE_PLAN_ID")).startsWith("BIGINT NOT NULL");
  }

  @Test
  @DisplayName("リリース計画IDは同じモジュールのreleases(id)を参照する外部キーを持ち、他スキーマへのFKは張らない")
  void shouldReferenceReleasesInSameSchema() {
    assertThat(table()).containsPattern("REFERENCES UNDECIDED_AG\\.RELEASES ?\\( ?ID ?\\)");
    assertThat(table()).doesNotContainPattern("REFERENCES UNDECIDED_(?!AG\\.)");
  }

  @Test
  @DisplayName("利用者名・内容は定数の最大文字数のVARCHAR NOT NULLで持ち、内容は2000文字（UC 制約1・制約2、F2、ADR-002）")
  void shouldDefineRequiredTextColumns() {
    assertThat(column("USER_NAME"))
        .isEqualTo("VARCHAR(" + Feedback.USER_NAME_MAX_LENGTH + ") NOT NULL");
    assertThat(column("CONTENT")).isEqualTo("VARCHAR(" + Feedback.CONTENT_MAX_LENGTH + ") NOT NULL");
    assertThat(column("CONTENT")).isEqualTo("VARCHAR(2000) NOT NULL");
  }

  @Test
  @DisplayName("分類・重要度は定数の最大文字数のVARCHARで、NULLを許し、値を固定するCHECK制約を持たない（任意のカテゴリー、ADR-004、F5）")
  void shouldDefineOptionalCategoryColumns() {
    assertThat(column("CATEGORY"))
        .isEqualTo("VARCHAR(" + Feedback.CATEGORY_MAX_LENGTH + ")");
    assertThat(column("IMPORTANCE"))
        .isEqualTo("VARCHAR(" + Feedback.IMPORTANCE_MAX_LENGTH + ")");
    assertThat(table())
        .doesNotContainPattern("CHECK \\(\\s*CATEGORY")
        .doesNotContainPattern("CHECK \\(\\s*IMPORTANCE");
  }

  @Test
  @DisplayName("状態はNOT NULLで、CHECK制約の値はFeedbackStatusのコード値（4値）と一致する（INF-AD-07 状態、ADR-003、F4）")
  void shouldConstrainStatusToStatusCodes() {
    // 列定義に続けて CHECK を書くと、IN の値の区切りのカンマで列定義の取り出しが切れるため、前方一致で確かめる
    assertThat(column("STATUS"))
        .startsWith("VARCHAR(" + Feedback.STATUS_MAX_LENGTH + ") NOT NULL");
    Matcher matcher = Pattern.compile("CHECK \\(\\s*STATUS IN \\(([^)]*)\\)").matcher(table());
    assertThat(matcher.find()).as("status の CHECK 制約がある").isTrue();
    List<String> codes =
        Arrays.stream(matcher.group(1).split(","))
            .map(code -> code.strip().replace("'", ""))
            .toList();

    assertThat(codes)
        .containsExactlyInAnyOrder(
            Arrays.stream(FeedbackStatus.values()).map(Enum::name).toArray(String[]::new));
  }

  @Test
  @DisplayName("作成日時・更新日時をTIMESTAMP NOT NULLで持つ（INF-AD-07 作成日時 必須、F10）")
  void shouldDefineTimestamps() {
    assertThat(column("CREATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
    assertThat(column("UPDATED_AT")).isEqualTo("TIMESTAMP NOT NULL");
  }

  @Test
  @DisplayName("楽観ロックのversion列をBIGINT NOT NULL DEFAULT 0で持つ")
  void shouldDefineVersionColumnInitializedToZero() {
    assertThat(column("VERSION")).isEqualTo("BIGINT NOT NULL DEFAULT 0");
  }

  @Test
  @DisplayName("UC-AD-015の範囲外の任意属性（関連機能・対応コメント）の列を持たない（F7）")
  void shouldNotDefineOutOfScopeColumns() {
    assertThat(table())
        .doesNotContainPattern("(?<![A-Z_])RELATED_FEATURE")
        .doesNotContainPattern("(?<![A-Z_])RESPONSE_COMMENT");
  }

  @Test
  @DisplayName("requirementBacklog の既存テーブル feedbacks を変更しない（別のテーブルとして作る、F6）")
  void shouldNotAlterExistingFeedbacksTable() {
    assertThat(script).doesNotContainPattern("UNDECIDED_AG\\.FEEDBACKS(?![A-Z_])");
  }
}
