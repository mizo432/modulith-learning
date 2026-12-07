package undecided.agiloom.productDiscovery.internal.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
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
import undecided.agiloom.productDiscovery.internal.ProductVisionRepository;
import undecided.agiloom.productDiscovery.spi.ProductVision;
import undecided.agiloom.productDiscovery.spi.ProductVisionStatus;
import undecided.agiloom.productDiscovery.spi.ProductVisionUpdated;
import undecided.supporting.snowflake.SnowflakeId;

@Tag("small")
@ExtendWith(MockitoExtension.class)
@DisplayName("UpdateProductVisionCommandServiceのテスト")
class UpdateProductVisionCommandServiceTest {

  private static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
  private static final LocalDateTime CREATED_TIME = LocalDateTime.of(2026, 12, 7, 17, 0);
  private static final LocalDateTime FIXED_TIME = LocalDateTime.of(2026, 12, 7, 19, 0);
  private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_TIME.atZone(ZONE).toInstant(), ZONE);

  @Mock private ProductVisionRepository productVisionRepository;
  @Mock private ApplicationEventPublisher eventPublisher;

  private UpdateProductVisionCommandService service;
  private SnowflakeId visionId;
  private ProductVision existing;

  @BeforeEach
  void setUp() {
    visionId = SnowflakeId.of(900L);
    existing =
        ProductVision.builder()
            .id(visionId)
            .targetUsers("旧対象者")
            .problem("旧課題")
            .futureVision("旧将来像")
            .status(ProductVisionStatus.PUBLISHED)
            .createdAt(CREATED_TIME)
            .updatedAt(CREATED_TIME)
            .build();
    service =
        new UpdateProductVisionCommandService(productVisionRepository, eventPublisher, FIXED_CLOCK);
  }

  private UpdateProductVisionCommand fullCommand() {
    return UpdateProductVisionCommand.builder()
        .productVisionId(visionId)
        .targetUsers("小規模開発チームのリーダー")
        .problem("要求の全体像が共有できず手戻りが多い")
        .futureVision("要求と実装が常につながっている開発")
        .build();
  }

  private void stubFindAndSave() {
    when(productVisionRepository.findById(visionId)).thenReturn(Optional.of(existing));
    when(productVisionRepository.save(any(ProductVision.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Test
  @DisplayName("Product Visionを更新したとき、全項目が更新されIDが返る")
  void shouldUpdateProductVisionWithAllFields() {
    stubFindAndSave();

    SnowflakeId result = service.execute(fullCommand());

    assertThat(result).isEqualTo(visionId);
    ArgumentCaptor<ProductVision> captor = ArgumentCaptor.forClass(ProductVision.class);
    verify(productVisionRepository).save(captor.capture());
    ProductVision saved = captor.getValue();
    assertThat(saved.getTargetUsers()).isEqualTo("小規模開発チームのリーダー");
    assertThat(saved.getProblem()).isEqualTo("要求の全体像が共有できず手戻りが多い");
    assertThat(saved.getFutureVision()).isEqualTo("要求と実装が常につながっている開発");
    assertThat(saved.getStatus()).isEqualTo(ProductVisionStatus.PUBLISHED);
    assertThat(saved.getCreatedAt()).isEqualTo(CREATED_TIME);
    assertThat(saved.getUpdatedAt()).isEqualTo(FIXED_TIME);
  }

  @Test
  @DisplayName("Product Visionを更新したとき、ProductVisionUpdatedイベントが発行される")
  void shouldPublishProductVisionUpdatedEvent() {
    stubFindAndSave();

    service.execute(fullCommand());

    ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
    verify(eventPublisher).publishEvent(captor.capture());
    assertThat(captor.getValue())
        .isInstanceOfSatisfying(
            ProductVisionUpdated.class,
            event -> {
              assertThat(event.productVisionId()).isEqualTo(visionId);
              assertThat(event.targetUsers()).isEqualTo("小規模開発チームのリーダー");
              assertThat(event.problem()).isEqualTo("要求の全体像が共有できず手戻りが多い");
              assertThat(event.futureVision()).isEqualTo("要求と実装が常につながっている開発");
              assertThat(event.occurredAt()).isEqualTo(FIXED_TIME);
            });
  }

  @Test
  @DisplayName("Product Visionが存在しないとき、EntityNotFoundExceptionとなる")
  void shouldThrowWhenProductVisionNotFound() {
    when(productVisionRepository.findById(visionId)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.execute(fullCommand()))
        .isInstanceOf(EntityNotFoundException.class);
  }

  @Test
  @DisplayName("対象者が空のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTargetUsersIsEmpty() {
    UpdateProductVisionCommand command =
        UpdateProductVisionCommand.builder()
            .productVisionId(visionId)
            .targetUsers("")
            .problem("課題")
            .futureVision("将来像")
            .build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("課題が空のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenProblemIsEmpty() {
    UpdateProductVisionCommand command =
        UpdateProductVisionCommand.builder()
            .productVisionId(visionId)
            .targetUsers("対象者")
            .problem("")
            .futureVision("将来像")
            .build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("目指す将来像が空のとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenFutureVisionIsEmpty() {
    UpdateProductVisionCommand command =
        UpdateProductVisionCommand.builder()
            .productVisionId(visionId)
            .targetUsers("対象者")
            .problem("課題")
            .futureVision("")
            .build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("対象者が1000文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenTargetUsersTooLong() {
    UpdateProductVisionCommand command =
        UpdateProductVisionCommand.builder()
            .productVisionId(visionId)
            .targetUsers("あ".repeat(1001))
            .problem("課題")
            .futureVision("将来像")
            .build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("課題が1000文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenProblemTooLong() {
    UpdateProductVisionCommand command =
        UpdateProductVisionCommand.builder()
            .productVisionId(visionId)
            .targetUsers("対象者")
            .problem("あ".repeat(1001))
            .futureVision("将来像")
            .build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("目指す将来像が1000文字を超えるとき、IllegalArgumentExceptionとなる")
  void shouldThrowWhenFutureVisionTooLong() {
    UpdateProductVisionCommand command =
        UpdateProductVisionCommand.builder()
            .productVisionId(visionId)
            .targetUsers("対象者")
            .problem("課題")
            .futureVision("あ".repeat(1001))
            .build();

    assertThatThrownBy(() -> service.execute(command))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
