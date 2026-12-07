package undecided.association.relationshipMgmt.personRole.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import undecided.TestcontainersConfiguration;

/**
 * affiliation テーブルのスキーマを検証する Medium テスト（#1183）。
 *
 * <p>テストプロファイルは Hibernate の create-drop でスキーマを生成するため、テーブルと列の存在は
 * エンティティ定義の確認になる。Flyway マイグレーション側は、クラスパス上のスクリプトの内容で検証する
 * （BacklogItemMigrationMediumTest の前例に倣う。本番相当の環境では Flyway の DDL が正本）。
 */
@Tag("medium")
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@DisplayName("Affiliationマイグレーションの統合テスト")
class AffiliationMigrationMediumTest {

  private static final String MIGRATION_SCRIPT =
      "db/migration/as/V20261207160000__add_affiliation_table.sql";

  @Autowired private JdbcTemplate jdbcTemplate;

  @Test
  @DisplayName("affiliationテーブルが作成されていること")
  void shouldCreateAffiliationTable() {
    Integer count =
        jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*) FROM information_schema.tables
            WHERE table_schema = 'undecided_as'
            AND table_name = 'affiliation'
            """,
            Integer.class);
    assertThat(count).isEqualTo(1);
  }

  @Test
  @DisplayName("affiliationテーブルに期待されるカラムが存在すること")
  void shouldAffiliationHaveExpectedColumns() {
    List<String> columns =
        jdbcTemplate.queryForList(
            """
            SELECT column_name FROM information_schema.columns
            WHERE table_schema = 'undecided_as'
            AND table_name = 'affiliation'
            ORDER BY column_name
            """,
            String.class);
    assertThat(columns)
        .containsExactly(
            "affiliation_id",
            "employee_id",
            "is_primary",
            "organization_id",
            "position",
            "valid_from",
            "valid_to");
  }

  @Test
  @DisplayName("Flywayマイグレーションスクリプトにaffiliationテーブルの作成が定義されていること")
  void shouldMigrationScriptCreateAffiliationTable() {
    String script = readClasspathResource(MIGRATION_SCRIPT);
    assertThat(script)
        .contains("CREATE TABLE undecided_as.affiliation")
        .contains("affiliation_id BIGINT PRIMARY KEY")
        .contains("employee_id BIGINT NOT NULL")
        .contains("organization_id BIGINT NOT NULL")
        .contains("position VARCHAR(50)")
        .contains("is_primary BOOLEAN NOT NULL")
        .contains("valid_from TIMESTAMP NOT NULL")
        .contains("valid_to TIMESTAMP");
  }

  private String readClasspathResource(String path) {
    try {
      return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
