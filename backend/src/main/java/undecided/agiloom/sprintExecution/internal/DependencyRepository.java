package undecided.agiloom.sprintExecution.internal;

import java.util.Collection;
import java.util.List;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import undecided.agiloom.sprintExecution.spi.Dependency;
import undecided.supporting.snowflake.SnowflakeId;

public interface DependencyRepository extends CrudRepository<Dependency, SnowflakeId>, PagingAndSortingRepository<Dependency, SnowflakeId> {

    List<Dependency> findBySourceItemId(SnowflakeId sourceItemId);

    List<Dependency> findByTargetItemId(SnowflakeId targetItemId);

    /** 指定した依存元群を持つ未削除の依存関係を返す（UC-SP-012 の循環判定用）。 */
    List<Dependency> findBySourceItemIdInAndDeletedAtIsNull(Collection<SnowflakeId> sourceItemIds);

    /** 指定した依存元群を持つ未削除の依存関係を登録日時・IDの昇順で返す（UC-SP-014）。 */
    List<Dependency> findBySourceItemIdInAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(
        Collection<SnowflakeId> sourceItemIds);

    /** 同じ依存元・依存先の未削除の依存関係があるかを返す（UC-SP-012 の重複判定用）。 */
    boolean existsBySourceItemIdAndTargetItemIdAndDeletedAtIsNull(
        SnowflakeId sourceItemId, SnowflakeId targetItemId);
}
