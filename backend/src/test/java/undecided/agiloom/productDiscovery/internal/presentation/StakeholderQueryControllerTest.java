package undecided.agiloom.productDiscovery.internal.presentation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import undecided.agiloom.productDiscovery.internal.query.StakeholderQueryService;
import undecided.agiloom.productDiscovery.spi.Stakeholder;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("StakeholderQueryControllerのテスト")
class StakeholderQueryControllerTest {

  @Mock private StakeholderQueryService stakeholderQueryService;

  private MockMvcTester mvc;

  @BeforeEach
  void setUp() {
    StakeholderQueryController controller =
        new StakeholderQueryController(stakeholderQueryService, new StakeholderResponseConverter());
    mvc =
        MockMvcTester.create(
            MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new StakeholderExceptionHandler())
                .build());
  }

  private Stakeholder stakeholder(long id, String name, String impactScope, String contactMethod) {
    return Stakeholder.builder()
        .id(SnowflakeId.of(id))
        .name(name)
        .organization("営業部")
        .interest("納期")
        .impactScope(impactScope)
        .contactMethod(contactMethod)
        .registeredAt(LocalDateTime.of(2026, 12, 9, 10, 0))
        .updatedAt(LocalDateTime.of(2026, 12, 9, 10, 0))
        .build();
  }

  @Test
  @DisplayName("IDを指定して参照したとき、200でステークホルダーの詳細が返る")
  void shouldReturnStakeholder() {
    when(stakeholderQueryService.findById(SnowflakeId.of(1L)))
        .thenReturn(Optional.of(stakeholder(1L, "佐藤花子", "PART", "CHAT")));

    var result = mvc.get().uri("/api/v1/stakeholders/1").exchange();

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("佐藤花子");
    assertThat(result).bodyJson().extractingPath("$.organization").isEqualTo("営業部");
    assertThat(result).bodyJson().extractingPath("$.interest").isEqualTo("納期");
    assertThat(result).bodyJson().extractingPath("$.impactScope").isEqualTo("PART");
    assertThat(result).bodyJson().extractingPath("$.contactMethod").isEqualTo("CHAT");
  }

  @Test
  @DisplayName("存在しないIDを参照したとき、404がProblem Detailsで返る")
  void shouldReturnNotFoundWhenStakeholderMissing() {
    when(stakeholderQueryService.findById(SnowflakeId.of(2L))).thenReturn(Optional.empty());

    var result = mvc.get().uri("/api/v1/stakeholders/2").exchange();

    assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
    assertThat(result).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(404);
  }

  @Test
  @DisplayName("数値でないIDを参照したとき、400がProblem Detailsで返る")
  void shouldReturnBadRequestWhenIdIsNotNumeric() {
    var result = mvc.get().uri("/api/v1/stakeholders/abc").exchange();

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
  }

  @Test
  @DisplayName("条件なしで一覧を参照したとき、クエリサービスの並びのまま全件が返る")
  void shouldReturnAllStakeholders() {
    when(stakeholderQueryService.search(null, null))
        .thenReturn(
            List.of(
                stakeholder(2L, "鈴木一郎", "ALL", "MAIL"),
                stakeholder(1L, "佐藤花子", "PART", "CHAT")));

    var result = mvc.get().uri("/api/v1/stakeholders").exchange();

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.length()").isEqualTo(2);
    assertThat(result).bodyJson().extractingPath("$[0].name").isEqualTo("鈴木一郎");
    assertThat(result).bodyJson().extractingPath("$[1].name").isEqualTo("佐藤花子");
  }

  @Test
  @DisplayName("影響範囲と連絡方法で絞り込んだとき、条件がクエリサービスに渡される")
  void shouldSearchByImpactScopeAndContactMethod() {
    when(stakeholderQueryService.search("PART", "CHAT"))
        .thenReturn(List.of(stakeholder(1L, "佐藤花子", "PART", "CHAT")));

    var result =
        mvc.get()
            .uri("/api/v1/stakeholders")
            .param("impactScope", "PART")
            .param("contactMethod", "CHAT")
            .exchange();

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.length()").isEqualTo(1);
    assertThat(result).bodyJson().extractingPath("$[0].impactScope").isEqualTo("PART");
    assertThat(result).bodyJson().extractingPath("$[0].contactMethod").isEqualTo("CHAT");
  }
}
