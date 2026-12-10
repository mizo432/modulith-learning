package undecided.agiloom.sprintExecution.internal.query;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import undecided.agiloom.sprintExecution.internal.NotificationRepository;
import undecided.agiloom.sprintExecution.spi.Notification;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * 通知の参照サービス（UC-SP-013 の送信結果の再読込用）。
 *
 * <p>通知（NT）領域に同名のサービス（{@code undecided.notification.internal}）があるため、Bean 名を明示する。
 */
@Service("sprintNotificationQueryService")
@Transactional(readOnly = true)
public class NotificationQueryService {

  private final NotificationRepository notificationRepository;

  public NotificationQueryService(NotificationRepository notificationRepository) {
    this.notificationRepository = notificationRepository;
  }

  /** 指定したIDの通知を、指定した順序で返す。存在しないIDは含めない。 */
  public List<Notification> findAllById(List<SnowflakeId> ids) {
    Map<SnowflakeId, Notification> byId =
        StreamSupport.stream(notificationRepository.findAllById(ids).spliterator(), false)
            .collect(Collectors.toMap(Notification::getId, Function.identity()));
    return ids.stream().filter(byId::containsKey).map(byId::get).toList();
  }
}
