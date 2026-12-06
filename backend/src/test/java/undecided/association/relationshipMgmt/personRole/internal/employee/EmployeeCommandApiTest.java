package undecided.association.relationshipMgmt.personRole.internal.employee;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.mizo432.shared.exception.NotFoundBusinessException;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.association.relationshipMgmt.personRole.spi.employees.dto.ChangeAffiliationCommand;
import undecided.association.relationshipMgmt.personRole.spi.employees.dto.InvalidateSimpleEmployeeCommand;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * {@link EmployeeCommandApi} の単体テストです。従業員無効化（UC-AS-PERSON-003）と所属変更（UC-AS-PERSON-007）の委譲とエラー応答を検証します。
 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("EmployeeCommandApiの単体テスト")
class EmployeeCommandApiTest {

  @Mock private InvalidateSimpleEmployeeCommand invalidateCommand;
  @Mock private ChangeAffiliationCommand changeAffiliationCommand;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new EmployeeCommandApi(invalidateCommand, changeAffiliationCommand))
            .setControllerAdvice(new EmployeeExceptionHandler())
            .build();
  }

  @Test
  @DisplayName("POST /invalidate で204を返し、コマンドへ委譲すること")
  void shouldDelegateInvalidateAndReturnNoContent() throws Exception {
    mockMvc
        .perform(post("/api/employees/4000000001/invalidate"))
        .andExpect(status().isNoContent());

    verify(invalidateCommand).invalidate(SnowflakeId.of(4000000001L));
  }

  @Test
  @DisplayName("対象の従業員が存在しない場合は404のProblem Detailsを返すこと")
  void shouldReturnNotFoundProblem() throws Exception {
    doThrow(new NotFoundBusinessException("Employee", "employeeId", "4000000001"))
        .when(invalidateCommand)
        .invalidate(any());

    mockMvc
        .perform(post("/api/employees/4000000001/invalidate"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.status").value(404));
  }

  @Test
  @DisplayName("既に無効な従業員の場合は409のProblem Detailsを返すこと")
  void shouldReturnConflictProblem() throws Exception {
    doThrow(new IllegalStateException("Employee is already inactive: 4000000001"))
        .when(invalidateCommand)
        .invalidate(any());

    mockMvc
        .perform(post("/api/employees/4000000001/invalidate"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.status").value(409))
        .andExpect(jsonPath("$.detail").value("Employee is already inactive: 4000000001"));
  }

  private static final String AFFILIATION_CHANGE_BODY =
      """
      {"organizationId": "200", "position": "課長", "validFrom": "2026-12-10"}
      """;

  @Test
  @DisplayName("POST /affiliation-changes で201と新しい所属IDを文字列で返し、コマンドへ委譲すること")
  void shouldDelegateAffiliationChangeAndReturnCreated() throws Exception {
    when(changeAffiliationCommand.change(
            SnowflakeId.of(4000000001L), SnowflakeId.of(200L), "課長", LocalDate.of(2026, 12, 10)))
        .thenReturn(SnowflakeId.of(9000000001L));

    mockMvc
        .perform(
            post("/api/employees/4000000001/affiliation-changes")
                .contentType(MediaType.APPLICATION_JSON)
                .content(AFFILIATION_CHANGE_BODY))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.affiliationId").value("9000000001"));
  }

  @Test
  @DisplayName("役職を省略した場合はnullで委譲すること")
  void shouldDelegateNullPositionWhenOmitted() throws Exception {
    when(changeAffiliationCommand.change(
            eq(SnowflakeId.of(4000000001L)),
            eq(SnowflakeId.of(200L)),
            isNull(),
            eq(LocalDate.of(2026, 12, 10))))
        .thenReturn(SnowflakeId.of(9000000001L));

    mockMvc
        .perform(
            post("/api/employees/4000000001/affiliation-changes")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"organizationId": "200", "validFrom": "2026-12-10"}
                    """))
        .andExpect(status().isCreated());
  }

  @Test
  @DisplayName("過去日や無効な組織など入力不正の場合は400のProblem Detailsを返すこと")
  void shouldReturnBadRequestProblemForInvalidAffiliationChange() throws Exception {
    when(changeAffiliationCommand.change(any(), any(), any(), any()))
        .thenThrow(new IllegalArgumentException("Organization is not active: 200"));

    mockMvc
        .perform(
            post("/api/employees/4000000001/affiliation-changes")
                .contentType(MediaType.APPLICATION_JSON)
                .content(AFFILIATION_CHANGE_BODY))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.detail").value("Organization is not active: 200"));
  }

  @Test
  @DisplayName("所属変更で従業員が存在しない場合は404のProblem Detailsを返すこと")
  void shouldReturnNotFoundProblemForAffiliationChange() throws Exception {
    when(changeAffiliationCommand.change(any(), any(), any(), any()))
        .thenThrow(new NotFoundBusinessException("Employee", "employeeId", "4000000001"));

    mockMvc
        .perform(
            post("/api/employees/4000000001/affiliation-changes")
                .contentType(MediaType.APPLICATION_JSON)
                .content(AFFILIATION_CHANGE_BODY))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.status").value(404));
  }

  @Test
  @DisplayName("所属変更で退社済みの従業員の場合は409のProblem Detailsを返すこと")
  void shouldReturnConflictProblemForAffiliationChange() throws Exception {
    when(changeAffiliationCommand.change(any(), any(), any(), any()))
        .thenThrow(new IllegalStateException("Employee is inactive: 4000000001"));

    mockMvc
        .perform(
            post("/api/employees/4000000001/affiliation-changes")
                .contentType(MediaType.APPLICATION_JSON)
                .content(AFFILIATION_CHANGE_BODY))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.status").value(409));
  }
}
