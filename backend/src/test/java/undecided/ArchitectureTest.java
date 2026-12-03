package undecided;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;
import jakarta.persistence.Entity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.springframework.data.repository.Repository;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;
import com.github.mizo432.shared.common.annotation.DoNotCall;
import com.github.mizo432.shared.common.annotation.VisibleForTesting;

@Tag("small")
@DisplayName("アーキテクチャ制約の検証テスト")
class ArchitectureTest {

  @AnalyzeClasses(
      packages = "undecided",
      importOptions = {ImportOption.DoNotIncludeTests.class})
  static class EntityLayerTest {
    @ArchTest
    static final ArchRule entity_classes_should_reside_in_spi_package =
        classes()
            .that()
            .areAnnotatedWith(Entity.class)
            .and()
            .haveNameNotMatching(".*BankMasterImport")
            .and()
            .haveNameNotMatching(".*BranchMasterImport")
            .and()
            .haveNameNotMatching(".*SnowflakeNode")
            .and()
            .haveNameNotMatching(".*Subset")
            .and()
            .resideOutsideOfPackage("com.github.mizo432.shared.sample..")
            .should()
            .resideInAPackage("..spi..")
            .because("Entityクラスはドメイン層(spiパッケージ)に配置されるべきです");
  }

  @AnalyzeClasses(
      packages = "undecided",
      importOptions = {ImportOption.DoNotIncludeTests.class})
  static class RepositoryLayerTest {
    @ArchTest
    static final ArchRule repository_classes_should_reside_in_internal_package =
        classes()
            .that()
            .areAssignableTo(Repository.class)
            .and()
            .resideOutsideOfPackage("com.github.mizo432.shared.sample..")
            .should()
            .resideInAnyPackage("..internal..", "..repository..")
            .because("Repositoryクラスはアプリケーション層(internalパッケージ)に配置されるべきです");
  }

  @AnalyzeClasses(
      packages = "undecided",
      importOptions = {ImportOption.DoNotIncludeTests.class})
  static class ServiceLayerTest {
    @ArchTest
    static final ArchRule service_classes_should_reside_in_internal_package =
        classes()
            .that()
            .areAnnotatedWith(Service.class)
            .should()
            .resideInAnyPackage("..internal..", "..config..", "..command..", "..query..")
            .because("Serviceクラスはアプリケーション層(internalパッケージ)またはインフラ構成(configパッケージ)に配置されるべきです");
  }

  @AnalyzeClasses(
      packages = "undecided",
      importOptions = {ImportOption.DoNotIncludeTests.class})
  static class ControllerLayerTest {
    @ArchTest
    static final ArchRule rest_controllers_should_reside_in_internal_package =
        classes()
            .that()
            .areAnnotatedWith(RestController.class)
            .should()
            .resideInAnyPackage("..internal..")
            .because("RESTコントローラーはプレゼンテーション層(internalパッケージ)に配置されるべきです");
  }

  @AnalyzeClasses(
      packages = "undecided",
      importOptions = {ImportOption.DoNotIncludeTests.class})
  static class AnnotationTest {
    @ArchTest
    static final ArchRule do_not_call_methods_should_be_deprecated =
        methods()
            .that()
            .areAnnotatedWith(DoNotCall.class)
            .should()
            .beAnnotatedWith(Deprecated.class)
            .because("DoNotCallアノテーションが付与されたメソッドは@Deprecatedも付与されるべきです")
            .allowEmptyShould(true);

    @ArchTest
    static final ArchRule visible_for_testing_methods_should_be_static =
        methods()
            .that()
            .areAnnotatedWith(VisibleForTesting.class)
            .should()
            .beStatic()
            .because("VisibleForTestingアノテーションが付与されたメソッドはstaticであるべきです")
            .allowEmptyShould(true);
  }

  @AnalyzeClasses(
      packages = "undecided",
      importOptions = {ImportOption.DoNotIncludeTests.class})
  static class CQRSTest {
    @ArchTest
    static final ArchRule rest_controllers_should_not_mix_query_and_command =
        classes()
            .that()
            .areAnnotatedWith(RestController.class)
            .should(new NoMixedQueryCommandCondition())
            .because("CQRSパターンに従い、RestControllerはQueryとCommandを混在させてはいけません");
  }

  @AnalyzeClasses(
      packages = "undecided",
      importOptions = {ImportOption.DoNotIncludeTests.class})
  static class PostMethodStatusTest {
    @ArchTest
    static final ArchRule post_methods_should_return_response_entity =
        methods()
            .that()
            .areAnnotatedWith(PostMapping.class)
            .should(new ReturnResponseTypeCondition())
            .because("POSTメソッドは正常系で201 Createdを返すためにResponseEntityを返すべきです");
  }

  @AnalyzeClasses(
      packages = "undecided",
      importOptions = {ImportOption.DoNotIncludeTests.class})
  static class PutMethodStatusTest {
    @ArchTest
    static final ArchRule put_methods_should_return_response_entity =
        methods()
            .that()
            .areAnnotatedWith(PutMapping.class)
            .should(new ReturnResponseTypeCondition())
            .because("PUTメソッドは正常系で204 No Contentを返すためにResponseEntityを返すべきです");
  }

  @AnalyzeClasses(
      packages = "undecided",
      importOptions = {ImportOption.DoNotIncludeTests.class})
  static class DeleteMethodStatusTest {
    @ArchTest
    static final ArchRule delete_methods_should_return_response_entity =
        methods()
            .that()
            .areAnnotatedWith(DeleteMapping.class)
            .should(new ReturnResponseTypeCondition())
            .because("DELETEメソッドは正常系で204 No Contentを返すためにResponseEntityを返すべきです");
  }

  @AnalyzeClasses(
      packages = "undecided",
      importOptions = {ImportOption.DoNotIncludeTests.class})
  static class PatchMethodStatusTest {
    @ArchTest
    static final ArchRule patch_methods_should_return_response_entity =
        methods()
            .that()
            .areAnnotatedWith(PatchMapping.class)
            .should(new ReturnResponseTypeCondition())
            .because("PATCHメソッドは正常系で204 No Contentを返すためにResponseEntityを返すべきです");
  }

  @AnalyzeClasses(
      packages = "undecided",
      importOptions = {ImportOption.DoNotIncludeTests.class})
  static class PackageCycleTest {
    @ArchTest
    static final ArchRule packages_should_be_free_of_cycles =
        slices()
            .assignedFrom(
                new SliceAssignment() {
                  @Override
                  public SliceIdentifier getIdentifierOf(JavaClass javaClass) {
                    String packageName = javaClass.getPackageName();
                    // 既知の循環が残る relationshipMgmt の spi.party 配下のうち、
                    // bankAccount／contact／phoneNumber のサブツリーは解消されるまで
                    // それぞれ1つのスライスとして扱う（解消は #1140 で対応する）。
                    // org／orgUnit 系の循環は #1139 で解消済みのため畳まない。
                    // この範囲と範囲外との間の循環は引き続き検出される
                    if (packageName.startsWith(
                        "undecided.association.relationshipMgmt.spi.party.bankAccount")) {
                      return SliceIdentifier.of(
                          "undecided.association.relationshipMgmt.spi.party.bankAccount");
                    }
                    if (packageName.startsWith(
                        "undecided.association.relationshipMgmt.spi.party.contact")) {
                      return SliceIdentifier.of(
                          "undecided.association.relationshipMgmt.spi.party.contact");
                    }
                    if (packageName.startsWith(
                        "undecided.association.relationshipMgmt.spi.party.phoneNumber")) {
                      return SliceIdentifier.of(
                          "undecided.association.relationshipMgmt.spi.party.phoneNumber");
                    }
                    if (packageName.startsWith(
                        "undecided.association.relationshipMgmt.personRole.spi.employee")) {
                      return SliceIdentifier.of(
                          "undecided.association.relationshipMgmt.personRole.spi.employee");
                    }
                    return SliceIdentifier.of(packageName);
                  }

                  @Override
                  public String getDescription() {
                    return "package";
                  }
                })
            .should()
            .beFreeOfCycles()
            .because("パッケージ間の循環参照は設計の境界を壊すため禁止する");
  }

  private static class ReturnResponseTypeCondition extends ArchCondition<JavaMethod> {
    private static final String RESPONSE_ENTITY_NAME = ResponseEntity.class.getName();

    ReturnResponseTypeCondition() {
      super("return ResponseEntity");
    }

    @Override
    public void check(JavaMethod javaMethod, ConditionEvents events) {
      JavaType returnType = javaMethod.getReturnType();
      String returnTypeName = returnType.getName();
      if (!RESPONSE_ENTITY_NAME.equals(returnTypeName)
          && !returnTypeName.startsWith("org.springframework.http.ResponseEntity<")) {
        events.add(
            SimpleConditionEvent.violated(
                javaMethod,
                javaMethod + " の戻り型は ResponseEntity であるべきですが、実際は " + returnTypeName + " です"));
      }
    }
  }

  private static class NoMixedQueryCommandCondition extends ArchCondition<JavaClass> {
    NoMixedQueryCommandCondition() {
      super("not mix query and command methods");
    }

    @Override
    public void check(JavaClass javaClass, ConditionEvents events) {
      boolean hasQuery = false;
      boolean hasCommand = false;

      for (JavaMethod method : javaClass.getMethods()) {
        if (method.isAnnotatedWith(GetMapping.class)) {
          hasQuery = true;
        }
        if (method.isAnnotatedWith(PostMapping.class)
            || method.isAnnotatedWith(PutMapping.class)
            || method.isAnnotatedWith(DeleteMapping.class)
            || method.isAnnotatedWith(PatchMapping.class)) {
          hasCommand = true;
        }
      }

      if (hasQuery && hasCommand) {
        events.add(
            SimpleConditionEvent.violated(
                javaClass, javaClass + " は Query(GET) と Command(POST/PUT/DELETE/PATCH) を混在させています"));
      }
    }
  }
}
