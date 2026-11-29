package undecided.supporting.databaseDef.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import undecided.ModulithDemoApplication;
import undecided.TestcontainersConfiguration;
import undecided.supporting.databaseDef.DatabaseInfo;
import undecided.supporting.databaseDef.SchemaInfo;

/**
 * データベース定義メタデータサービスの統合テスト（#237 UC-01 / #238 UC-02）。
 *
 * <p>実装済みの {@link DatabaseMetadataService} に対して、Testcontainers の PostgreSQL を使って
 * データベース一覧・スキーマ一覧・キャッシュ・エラーの挙動を検証します。 サービスはキャッシュを持つため、テストごとに新しいインスタンスを生成してキャッシュの影響を排除します。
 */
@Tag("medium")
@SpringBootTest(classes = ModulithDemoApplication.class)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("データベース定義メタデータサービス")
class DatabaseMetadataServiceMediumTest {

  private static final String SCHEMA_WITH_COMMENT = "dbdef_test_comment";
  private static final String SCHEMA_FOR_CACHE = "dbdef_test_cache";

  @Autowired private DataSource dataSource;
  @Autowired private JdbcTemplate jdbcTemplate;

  private DatabaseMetadataService metadataService;

  @BeforeEach
  void setUp() {
    metadataService = new DatabaseMetadataService(dataSource);
  }

  @AfterEach
  void tearDown() {
    jdbcTemplate.execute("DROP SCHEMA IF EXISTS " + SCHEMA_WITH_COMMENT);
    jdbcTemplate.execute("DROP SCHEMA IF EXISTS " + SCHEMA_FOR_CACHE);
  }

  private String currentDatabase() {
    return jdbcTemplate.queryForObject("SELECT current_database()", String.class);
  }

  @Test
  @DisplayName("データベース一覧を取得したとき、接続中のデータベースが含まれ、その説明は製品名で始まる")
  void listDatabasesContainsCurrentDatabase() {
    List<DatabaseInfo> databases = metadataService.listDatabases();

    assertThat(databases)
        .filteredOn(db -> db.databaseName().equals(currentDatabase()))
        .singleElement()
        .satisfies(db -> assertThat(db.description()).startsWith("PostgreSQL"));
  }

  @Test
  @DisplayName("スキーマ一覧を取得したとき、コメントはカナ名と説明に分割されて返る")
  void listSchemasParsesComment() {
    jdbcTemplate.execute("CREATE SCHEMA " + SCHEMA_WITH_COMMENT);
    jdbcTemplate.execute(
        "COMMENT ON SCHEMA " + SCHEMA_WITH_COMMENT + " IS 'テストスキーマ;テスト用の説明です'");

    List<SchemaInfo> schemas = metadataService.listSchemas(currentDatabase());

    assertThat(schemas)
        .filteredOn(schema -> schema.schemaName().equals(SCHEMA_WITH_COMMENT))
        .singleElement()
        .satisfies(
            schema -> {
              assertThat(schema.schemaKanaName()).isEqualTo("テストスキーマ");
              assertThat(schema.description()).isEqualTo("テスト用の説明です");
            });
  }

  @Test
  @DisplayName("スキーマ一覧を取得したとき、システムスキーマは含まれない")
  void listSchemasExcludesSystemSchemas() {
    List<SchemaInfo> schemas = metadataService.listSchemas(currentDatabase());

    assertThat(schemas)
        .allSatisfy(
            schema -> {
              assertThat(schema.schemaName()).doesNotStartWith("pg_");
              assertThat(schema.schemaName()).isNotEqualTo("information_schema");
            });
  }

  @Test
  @DisplayName("接続中のカタログと異なるデータベース名を指定したとき、例外が発生する")
  void listSchemasWithUnknownDatabaseThrows() {
    assertThatThrownBy(() -> metadataService.listSchemas("no_such_database"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("スキーマ一覧はキャッシュされ、削除後もキャッシュ有効期間内は一覧に残る")
  void listSchemasUsesCache() {
    jdbcTemplate.execute("CREATE SCHEMA " + SCHEMA_FOR_CACHE);

    List<SchemaInfo> first = metadataService.listSchemas(currentDatabase());
    assertThat(first).anyMatch(schema -> schema.schemaName().equals(SCHEMA_FOR_CACHE));

    jdbcTemplate.execute("DROP SCHEMA " + SCHEMA_FOR_CACHE);

    List<SchemaInfo> second = metadataService.listSchemas(currentDatabase());
    assertThat(second).anyMatch(schema -> schema.schemaName().equals(SCHEMA_FOR_CACHE));
  }
}
