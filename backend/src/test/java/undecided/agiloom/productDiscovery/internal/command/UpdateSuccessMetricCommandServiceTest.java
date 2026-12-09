package undecided.agiloom.productDiscovery.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import undecided.agiloom.productDiscovery.internal.SuccessMetricRepository;
import undecided.agiloom.productDiscovery.spi.SuccessMetric;
import undecided.agiloom.productDiscovery.spi.SuccessMetricUpdated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("UpdateSuccessMetricCommandServiceのテスト")
class UpdateSuccessMetricCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 1, 9, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 9, 10, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private SuccessMetricRepository successMetricRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateSuccessMetricCommandService service;
  private SnowflakeId successMetricId;
  private SnowflakeId productGoalId;
  private SuccessMetric existing;

  @BeforeEach
  void setUp() {
    successMetricId = SnowflakeId.of(856L);
    productGoalId = SnowflakeId.of(804L);
    existing =
        SuccessMetric.builder()
            .id(successMetricId)
            .productGoalId(productGoalId)
            .name("週次アクティブユーザー数")
            .definition("1週間に1回以上ログインしたユーザーの数")
            .unit("人")
            .baseline(new BigDecimal("120.5"))
            .targetValue(new BigDecimal("300"))
            .dataSource("アクセスログ")
            .updateFrequency("WEEKLY")
            .createdAt(CREATED_AT)
            .updatedAt(CREATED_AT)
            .build();
    service = new UpdateSuccessMetricCommandService(successMetricRepository, eventPublisher, FIXED_CLOCK);
  }

  private UpdateSuccessMetricCommand.UpdateSuccessMetricCommandBuilder validCommand() {
    return UpdateSuccessMetricCommand.builder()
        .successMetricId(successMetricId)
        .name("月次アクティブユーザー数")
        .definition("1か月に1回以上ログインしたユーザーの数");
  }

  private UpdateSuccessMetricCommand fullCommand() {
    return validCommand()
        .unit("名")
        .baseline(new BigDecimal("150"))
        .targetValue(new BigDecimal("500.25"))
        .dataSource("認証ログ")
        .updateFrequency("MONTHLY")
        .build();
  }

  private void stubFound() {
    when(successMetricRepository.findById(successMetricId)).thenReturn(Optional.of(existing));
    when(successMetricRepository.save(any(SuccessMetric.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  private SuccessMetric capturedSaved() {
    ArgumentCaptor<SuccessMetric> captor = ArgumentCaptor.forClass(SuccessMetric.class);
    verify(successMetricRepository).save(captor.capture());
    return captor.getValue();
  }

  private void assertRejected(UpdateSuccessMetricCommand command) {
    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
    verifyNoInteractions(successMetricRepository, eventPublisher);
  }

  private void assertAccepted(UpdateSuccessMetricCommand command) {
    stubFound();
    assertThat(service.execute(command)).isEqualTo(successMetricId);
  }

  @Test
  @DisplayName("成功指標を更新したとき、全項目が更新されIDが返る")
  void shouldUpdateAllFields() {
    stubFound();

    SnowflakeId result = service.execute(fullCommand());

    assertThat(result).isEqualTo(successMetricId);
    SuccessMetric saved = capturedSaved();
    assertThat(saved.getName()).isEqualTo("月次アクティブユーザー数");
    assertThat(saved.getDefinition()).isEqualTo("1か月に1回以上ログインしたユーザーの数");
    assertThat(saved.getUnit()).isEqualTo("名");
    assertThat(saved.getBaseline()).isEqualByComparingTo("150");
    assertThat(saved.getTargetValue()).isEqualByComparingTo("500.25");
    assertThat(saved.getDataSource()).isEqualTo("認証ログ");
    assertThat(saved.getUpdateFrequency()).isEqualTo("MONTHLY");
  }

  @Test
  @DisplayName("成功指標を更新したとき、所属Product Goalと登録日時は変わらず更新日時が更新される")
  void shouldKeepProductGoalAndCreatedAt() {
    stubFound();

    service.execute(fullCommand());

    SuccessMetric saved = capturedSaved();
    assertThat(saved.getId()).isEqualTo(successMetricId);
    assertThat(saved.getProductGoalId()).isEqualTo(productGoalId);
    assertThat(saved.getCreatedAt()).isEqualTo(CREATED_AT);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("成功指標を更新したとき、SuccessMetricUpdatedイベントが更新後の内容で発行される")
  void shouldPublishSuccessMetricUpdatedEvent() {
    stubFound();

    service.execute(fullCommand());

    ArgumentCaptor<SuccessMetricUpdated> captor =
        ArgumentCaptor.forClass(SuccessMetricUpdated.class);
    verify(eventPublisher).publishEvent(captor.capture());
    SuccessMetricUpdated event = captor.getValue();
    assertThat(event.successMetricId()).isEqualTo(successMetricId);
    assertThat(event.productGoalId()).isEqualTo(productGoalId);
    assertThat(event.name()).isEqualTo("月次アクティブユーザー数");
    assertThat(event.definition()).isEqualTo("1か月に1回以上ログインしたユーザーの数");
    assertThat(event.unit()).isEqualTo("名");
    assertThat(event.baseline()).isEqualByComparingTo("150");
    assertThat(event.targetValue()).isEqualByComparingTo("500.25");
    assertThat(event.dataSource()).isEqualTo("認証ログ");
    assertThat(event.updateFrequency()).isEqualTo("MONTHLY");
    assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("任意項目を省略・空白で更新したとき、nullに更新される")
  void shouldClearOptionalFields() {
    stubFound();

    service.execute(validCommand().unit(" ").dataSource("").updateFrequency("  ").build());

    SuccessMetric saved = capturedSaved();
    assertThat(saved.getUnit()).isNull();
    assertThat(saved.getBaseline()).isNull();
    assertThat(saved.getTargetValue()).isNull();
    assertThat(saved.getDataSource()).isNull();
    assertThat(saved.getUpdateFrequency()).isNull();
  }

  @Test
  @DisplayName("対象の成功指標が存在しないとき、EntityNotFoundExceptionとなりイベントは発行されない")
  void shouldThrowWhenSuccessMetricNotFound() {
    when(successMetricRepository.findById(successMetricId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(fullCommand()))
        .isInstanceOf(EntityNotFoundException.class);
    verify(successMetricRepository, never()).save(any(SuccessMetric.class));
    verifyNoInteractions(eventPublisher);
  }

  @Test
  @DisplayName("指標名が未入力のとき、IllegalArgumentExceptionとなる")
  void shouldRejectNullName() {
    assertRejected(validCommand().name(null).build());
  }

  @Test
  @DisplayName("指標名が空白のみのとき、IllegalArgumentExceptionとなる")
  void shouldRejectBlankName() {
    assertRejected(validCommand().name("   ").build());
  }

  @Test
  @DisplayName("定義が未入力のとき、IllegalArgumentExceptionとなる")
  void shouldRejectNullDefinition() {
    assertRejected(validCommand().definition(null).build());
  }

  @Test
  @DisplayName("定義が空白のみのとき、IllegalArgumentExceptionとなる")
  void shouldRejectBlankDefinition() {
    assertRejected(validCommand().definition(" ").build());
  }

  @Test
  @DisplayName("指標名が100文字のとき、更新できる")
  void shouldAcceptNameAtMaxLength() {
    assertAccepted(validCommand().name("あ".repeat(SuccessMetric.NAME_MAX_LENGTH)).build());
  }

  @Test
  @DisplayName("指標名が101文字のとき、IllegalArgumentExceptionとなる")
  void shouldRejectNameOverMaxLength() {
    assertRejected(validCommand().name("あ".repeat(SuccessMetric.NAME_MAX_LENGTH + 1)).build());
  }

  @Test
  @DisplayName("単位が20文字のとき、更新できる")
  void shouldAcceptUnitAtMaxLength() {
    assertAccepted(validCommand().unit("あ".repeat(SuccessMetric.UNIT_MAX_LENGTH)).build());
  }

  @Test
  @DisplayName("単位が21文字のとき、IllegalArgumentExceptionとなる")
  void shouldRejectUnitOverMaxLength() {
    assertRejected(validCommand().unit("あ".repeat(SuccessMetric.UNIT_MAX_LENGTH + 1)).build());
  }

  @Test
  @DisplayName("データ元が200文字のとき、更新できる")
  void shouldAcceptDataSourceAtMaxLength() {
    assertAccepted(
        validCommand().dataSource("あ".repeat(SuccessMetric.DATA_SOURCE_MAX_LENGTH)).build());
  }

  @Test
  @DisplayName("データ元が201文字のとき、IllegalArgumentExceptionとなる")
  void shouldRejectDataSourceOverMaxLength() {
    assertRejected(
        validCommand().dataSource("あ".repeat(SuccessMetric.DATA_SOURCE_MAX_LENGTH + 1)).build());
  }

  @Test
  @DisplayName("更新頻度が50文字のとき、更新できる")
  void shouldAcceptUpdateFrequencyAtMaxLength() {
    assertAccepted(
        validCommand().updateFrequency("A".repeat(SuccessMetric.CATEGORY_CODE_MAX_LENGTH)).build());
  }

  @Test
  @DisplayName("更新頻度が51文字のとき、IllegalArgumentExceptionとなる")
  void shouldRejectUpdateFrequencyOverMaxLength() {
    assertRejected(
        validCommand()
            .updateFrequency("A".repeat(SuccessMetric.CATEGORY_CODE_MAX_LENGTH + 1))
            .build());
  }

  @Test
  @DisplayName("更新頻度がコード形式でないとき、IllegalArgumentExceptionとなる")
  void shouldRejectUpdateFrequencyNotCode() {
    assertRejected(validCommand().updateFrequency("weekly").build());
  }

  @Test
  @DisplayName("基準値・目標値が整数部16桁・小数部4桁のとき、更新できる")
  void shouldAcceptMetricValuesAtMaxDigits() {
    assertAccepted(
        validCommand()
            .baseline(new BigDecimal("9999999999999999.9999"))
            .targetValue(new BigDecimal("-9999999999999999.9999"))
            .build());
  }

  @Test
  @DisplayName("基準値の整数部が17桁のとき、IllegalArgumentExceptionとなる")
  void shouldRejectBaselineWithTooManyIntegerDigits() {
    assertRejected(validCommand().baseline(new BigDecimal("10000000000000000")).build());
  }

  @Test
  @DisplayName("目標値の小数部が5桁のとき、IllegalArgumentExceptionとなる")
  void shouldRejectTargetValueWithTooManyFractionDigits() {
    assertRejected(validCommand().targetValue(new BigDecimal("1.00001")).build());
  }
}
