package undecided.association.relationshipMgmt.personRole.internal.employee;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.github.mizo432.shared.exception.NotFoundBusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.association.relationshipMgmt.personRole.spi.employees.dto.InvalidateSimpleEmployeeCommand;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link EmployeeCommandApi} の単体テストです。従業員無効化（UC-AS-PERSON-003）の委譲とエラー応答を検証します。 */
@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("EmployeeCommandApiの単体テスト")
class EmployeeCommandApiTest {

  @Mock private InvalidateSimpleEmployeeCommand invalidateCommand;

  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    mockMvc =
        MockMvcBuilders.standaloneSetup(new EmployeeCommandApi(invalidateCommand))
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
}
