package undecided.agiloom.qualityVerification.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.testcontainers.containers.PostgreSQLContainer;
import undecided.TestcontainersConfiguration;
import undecided.agiloom.qualityVerification.spi.DefinitionOfDone;

/**
 * Definition of Done（INF-QL-01）の Flyway マイグレーションを実 PostgreSQL に適用するテスト（UC-QL-001、spec1033-task.md
 * 「実PostgreSQLへFlywayを適用するマイグレーションテストを medium テストに含める」）。
 *
 * <p>テストプロファイルは Hibernate の create-drop でスキーマを作り、アプリの起動では Flyway を適用しない。また ag フォルダには同じ
 * バージョンのスクリプトがあり、フォルダ全体は Flyway で適用できない（今回の対象外）。そのため、DoD のテーブルを作成するスクリプトだけを
 * 一時ディレクトリにコピーし、Testcontainers の PostgreSQL に作った新しい database へ Flyway API で適用する
 * （docs/plans/issue-1033-plan.md D11）。列の長さは DefinitionOfDone の定数と比べ、数値を直書きしない（ADR-002）。
 */
@Tag("medium")
@SpringJUnitConfig(TestcontainersConfiguration.class)
@DisplayName("Definition of DoneのFlywayマイグレーションの実PostgreSQL適用テスト（UC-QL-001）")
class DefinitionOfDoneMigrationMediumTest {

  private static final String AG_MIGRATIONS = "classpath:db/migration/ag/*.sql";
  private static final Pattern CREATE_DOD_TABLE =
      Pattern.compile("CREATE TABLE (IF NOT EXISTS )?UNDECIDED_AG\\.DEFINITIONS_OF_DONE ?\\(");
  private static final Pattern VERSION = Pattern.compile("^V(\\d+)__.+\\.sql$");

  /** spec1033-task.md「実装方針」の時点の ag フォルダの最新バージョン（V20261227100000）。これより後にする。 */
  private static final long LATEST_EXISTING_VERSION = 20261227100000L;

  private static final String DATABASE = "dod_migration_medium_test";
  private static final String SCHEMA = "undecided_ag";
  private static final String DOD_TABLE = "definitions_of_done";
  private static final String CRITERIA_TABLE = "definition_of_done_criteria";

  @Autowired private PostgreSQLContainer<?> postgres;

  @TempDir private Path migrationDir;

  private Resource[] agScripts;
  private Resource dodScript;
  private MigrateResult migrateResult;

  @BeforeEach
  void setUp() throws Exception {
    agScripts = new PathMatchingResourcePatternResolver().getResources(AG_MIGRATIONS);
    dodScript = scriptCreatingDefinitionsOfDone();
    recreateDatabase();
    Files.copy(
        dodScript.getInputStream(),
        migrationDir.resolve(Objects.requireNonNull(dodScript.getFilename())));
    migrateResult =
        Flyway.configure()
            .dataSource(databaseUrl(), postgres.getUsername(), postgres.getPassword())
            .locations("filesystem:" + migrationDir.toAbsolutePath())
            .schemas(SCHEMA)
            .createSchemas(true)
            .load()
            .migrate();
  }

  @AfterEach
  void tearDown() throws SQLException {
    try (Connection connection = adminConnection();
        Statement statement = connection.createStatement()) {
      statement.execute("DROP DATABASE IF EXISTS " + DATABASE + " WITH (FORCE)");
    }
  }

  private Connection adminConnection() throws SQLException {
    return DriverManager.getConnection(
        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
  }

  private String databaseUrl() {
    return "jdbc:postgresql://%s:%d/%s"
        .formatted(
            postgres.getHost(),
            postgres.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT),
            DATABASE);
  }

  private Connection connection() throws SQLException {
    return DriverManager.getConnection(
        databaseUrl(), postgres.getUsername(), postgres.getPassword());
  }

  private void recreateDatabase() throws SQLException {
    try (Connection connection = adminConnection();
        Statement statement = connection.createStatement()) {
      statement.execute("DROP DATABASE IF EXISTS " + DATABASE + " WITH (FORCE)");
      statement.execute("CREATE DATABASE " + DATABASE);
    }
  }

  private static String normalized(Resource resource) {
    try (InputStream in = resource.getInputStream()) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8)
          .toUpperCase(Locale.ROOT)
          .replaceAll("\\s+", " ");
    } catch (IOException e) {
      throw new IllegalStateException(e);
    }
  }

  /** DoD のテーブルを作成するスクリプトを ag フォルダから 1 つだけ探す。 */
  private Resource scriptCreatingDefinitionsOfDone() {
    List<Resource> candidates =
        Arrays.stream(agScripts)
            .filter(resource -> CREATE_DOD_TABLE.matcher(normalized(resource)).find())
            .toList();
    assertThat(candidates)
        .as("definitions_of_done を作成するマイグレーションスクリプトが ag フォルダに 1 つある")
        .hasSize(1);
    return candidates.get(0);
  }

  private static long version(Resource resource) {
    Matcher matcher = VERSION.matcher(Objects.requireNonNull(resource.getFilename()));
    assertThat(matcher.matches()).as("%s は V<数字>__<説明>.sql の形", resource.getFilename()).isTrue();
    return Long.parseLong(matcher.group(1));
  }

  private @Nullable Integer characterMaximumLength(
      String table, String column) throws SQLException {
    try (Connection connection = connection();
        PreparedStatement statement =
            connection.prepareStatement(
                "SELECT character_maximum_length FROM information_schema.columns"
                    + " WHERE table_schema = ? AND table_name = ? AND column_name = ?")) {
      statement.setString(1, SCHEMA);
      statement.setString(2, table);
      statement.setString(3, column);
      try (ResultSet rs = statement.executeQuery()) {
        assertThat(rs.next()).as("列 %s.%s がある", table, column).isTrue();
        int length = rs.getInt(1);
        return rs.wasNull() ? null : length;
      }
    }
  }

  /** テーブルの列名から、データ型と NULL を許すかを「型:YES/NO」の形で返す。 */
  private List<String> columns(String table) throws SQLException {
    try (Connection connection = connection();
        PreparedStatement statement =
            connection.prepareStatement(
                "SELECT column_name, data_type, is_nullable FROM information_schema.columns"
                    + " WHERE table_schema = ? AND table_name = ? ORDER BY column_name")) {
      statement.setString(1, SCHEMA);
      statement.setString(2, table);
      List<String> columns = new ArrayList<>();
      try (ResultSet rs = statement.executeQuery()) {
        while (rs.next()) {
          columns.add(rs.getString(1) + " " + rs.getString(2) + ":" + rs.getString(3));
        }
      }
      return columns;
    }
  }

  private void execute(String sql) throws SQLException {
    try (Connection connection = connection();
        Statement statement = connection.createStatement()) {
      statement.execute(sql);
    }
  }

  private static final String INSERT_DOD =
      "INSERT INTO undecided_ag.definitions_of_done"
          + " (id, scrum_team_id, title, created_by, created_at, updated_at)"
          + " VALUES (%d, %d, 'DoD', 8001, TIMESTAMP '2026-12-19 10:30:00',"
          + " TIMESTAMP '2026-12-19 10:30:00')";

  private static final String INSERT_CRITERION =
      "INSERT INTO undecided_ag.definition_of_done_criteria"
          + " (id, definition_of_done_id, content, display_order) VALUES (%d, %d, 'テスト合格', 0)";

  private static String sqlState(Throwable thrown) {
    return ((SQLException) thrown).getSQLState();
  }

  @Test
  @DisplayName("バージョンは既存の最新（V20261227100000）より後で、agフォルダの他のスクリプトと重複しない（spec1033-task.md）")
  void shouldUseNewUniqueVersion() {
    long version = version(dodScript);

    assertThat(version).isGreaterThan(LATEST_EXISTING_VERSION);
    assertThat(
            Arrays.stream(agScripts)
                .filter(resource -> resource != dodScript)
                .filter(resource -> VERSION.matcher(Objects.requireNonNull(resource.getFilename())).matches())
                .map(DefinitionOfDoneMigrationMediumTest::version))
        .doesNotContain(version);
  }

  @Test
  @DisplayName("新しいdatabaseにFlywayで適用でき、スクリプト1つが成功する")
  void shouldMigrateSuccessfully() {
    assertThat(migrateResult.success).isTrue();
    assertThat(migrateResult.migrationsExecuted).isEqualTo(1);
  }

  @Test
  @DisplayName("definitions_of_doneは、ID・スクラムチームID・定義者がBIGINT、タイトル・version・作成日時・更新日時を持ち、すべてNOT NULL（M5・M6・M9）")
  void shouldCreateDefinitionsOfDoneColumns() throws SQLException {
    assertThat(columns(DOD_TABLE))
        .containsExactlyInAnyOrder(
            "created_at timestamp without time zone:NO",
            "created_by bigint:NO",
            "id bigint:NO",
            "scrum_team_id bigint:NO",
            "title character varying:NO",
            "updated_at timestamp without time zone:NO",
            "version bigint:NO");
  }

  @Test
  @DisplayName("definition_of_done_criteriaは、ID・DoDのIDがBIGINT、内容・表示順を持ち、すべてNOT NULL（M2）")
  void shouldCreateCriteriaColumns() throws SQLException {
    assertThat(columns(CRITERIA_TABLE))
        .containsExactlyInAnyOrder(
            "content character varying:NO",
            "definition_of_done_id bigint:NO",
            "display_order integer:NO",
            "id bigint:NO");
  }

  @Test
  @DisplayName("タイトルと項目の内容の列の長さは、DefinitionOfDoneの定数（TITLE_MAX_LENGTH・CRITERION_MAX_LENGTH）と等しい（ADR-002、UC 制約2）")
  void shouldMatchLengthConstants() throws SQLException {
    assertThat(characterMaximumLength(DOD_TABLE, "title"))
        .isEqualTo(DefinitionOfDone.TITLE_MAX_LENGTH);
    assertThat(characterMaximumLength(CRITERIA_TABLE, "content"))
        .isEqualTo(DefinitionOfDone.CRITERION_MAX_LENGTH);
  }

  @Test
  @DisplayName("versionを省略して挿入すると0になる（楽観ロック、M6）")
  void shouldDefaultVersionToZero() throws SQLException {
    execute(INSERT_DOD.formatted(1L, 2001L));

    try (Connection connection = connection();
        Statement statement = connection.createStatement();
        ResultSet rs =
            statement.executeQuery("SELECT version FROM undecided_ag.definitions_of_done")) {
      assertThat(rs.next()).isTrue();
      assertThat(rs.getLong(1)).isZero();
    }
  }

  @Test
  @DisplayName("同じスクラムチームのDoDを2つ挿入すると一意制約違反（23505）になる（D1）")
  void shouldRejectSecondDefinitionOfSameTeam() throws SQLException {
    execute(INSERT_DOD.formatted(1L, 2001L));
    execute(INSERT_DOD.formatted(2L, 2002L));

    assertThatThrownBy(() -> execute(INSERT_DOD.formatted(3L, 2001L)))
        .isInstanceOf(SQLException.class)
        .satisfies(e -> assertThat(sqlState(e)).isEqualTo("23505"));
  }

  @Test
  @DisplayName("存在しないDoDを指す項目を挿入すると外部キー違反（23503）になる（同じスキーマ内のFK）")
  void shouldRejectCriterionOfMissingDefinition() throws SQLException {
    execute(INSERT_DOD.formatted(1L, 2001L));
    execute(INSERT_CRITERION.formatted(10L, 1L));

    assertThatThrownBy(() -> execute(INSERT_CRITERION.formatted(11L, 999L)))
        .isInstanceOf(SQLException.class)
        .satisfies(e -> assertThat(sqlState(e)).isEqualTo("23503"));
  }
}
