package undecided.association.relationshipMgmt.orgRole.internal.organization;

import jakarta.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import undecided.association.relationshipMgmt.orgRole.spi.OrganizationChangeHistory;
import undecided.association.relationshipMgmt.orgRole.spi.OrganizationChangeHistoryQuery;
import undecided.supporting.snowflake.SnowflakeId;

/** {@link OrganizationChangeHistoryQuery} の実装クラスです。 */
@RequiredArgsConstructor
@Service
public class OrganizationChangeHistoryQueryImpl implements OrganizationChangeHistoryQuery {

  private final OrganizationChangeHistoryRepository historyRepository;

  @Override
  public List<OrganizationChangeHistory> search(
      @Nullable SnowflakeId organizationId,
      @Nullable String changeType,
      @Nullable LocalDateTime changedFrom,
      @Nullable LocalDateTime changedTo) {
    Specification<OrganizationChangeHistory> specification =
        (root, query, criteriaBuilder) -> {
          List<Predicate> predicates = new ArrayList<>();
          if (organizationId != null) {
            predicates.add(criteriaBuilder.equal(root.get("organizationId"), organizationId));
          }
          if (changeType != null) {
            predicates.add(criteriaBuilder.equal(root.get("changeType"), changeType));
          }
          if (changedFrom != null) {
            predicates.add(
                criteriaBuilder.greaterThanOrEqualTo(root.get("changedAt"), changedFrom));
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
