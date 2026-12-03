@ApplicationModule(
    id = "relationshipMgmt",
    displayName = "関係管理サブドメイン",
    allowedDependencies = {"agiloom", "common", "value", "converter", "entity", "sensitive", "supporting :: snowflake"})
@NamedInterface(propagate = true)
@NullMarked
package undecided.association.relationshipMgmt;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
import org.springframework.modulith.NamedInterface;
