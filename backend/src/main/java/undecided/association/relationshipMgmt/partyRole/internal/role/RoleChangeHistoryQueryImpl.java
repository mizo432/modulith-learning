package undecided.association.relationshipMgmt.partyRole.internal.role;

import jakarta.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import undecided.association.relationshipMgmt.partyRole.spi.role.RoleChangeHistory;
import undecided.association.relationshipMgmt.partyRole.spi.role.RoleChangeHistoryQuery;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link RoleChangeHistoryQuery} の実装クラスです。 */
@RequiredArgsConstructor
@Service
public class RoleChangeHistoryQueryImpl implements RoleChangeHistoryQuery {

  private final RoleChangeHistoryRepository historyRepository;

  @Override
  public List<RoleChangeHistory> search(
      @Nullable SnowflakeId roleId,
      @Nullable String changeType,
      @Nullable LocalDateTime changedFrom,
      @Nullable LocalDateTime changedTo) {
    Specification<RoleChangeHistory> specification =
        (root, query, criteriaBuilder) -> {
          List<Predicate> predicates = new ArrayList<>();
          if (roleId != null) {
            predicates.add(criteriaBuilder.equal(root.get("roleId"), roleId));
          }
          if (changeType != null) {
            predicates.add(criteriaBuilder.equal(root.get("changeType"), changeType));
          }
          if (changedFrom != null) {
            predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("changedAt"), changedFrom));
          }
          if (changedTo != null) {
            predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("changedAt"), changedTo));
          }
          return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    Sort sort = Sort.by(Sort.Order.desc("changedAt"), Sort.Order.desc("historyId"));
    return historyRepository.findAll(specification, sort);
  }
}
