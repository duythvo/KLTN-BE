package fit.iuh;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Bộ kiểm thử kiến trúc (Architecture Tests) bằng ArchUnit.
 * Cưỡng chế ranh giới 3 phân hệ cấp cao: shared, innovation, evaluation.
 */
@AnalyzeClasses(packages = "fit.iuh", importOptions = {ImportOption.DoNotIncludeTests.class})
public class ArchitectureBoundaryTest {

    @ArchTest
    public static final ArchRule controllers_should_not_be_called_by_services =
            noClasses().that().resideInAnyPackage("..service..", "..repository..")
                    .should().dependOnClassesThat().resideInAPackage("..controller..");

    @ArchTest
    public static final ArchRule repositories_should_not_depend_on_controllers =
            noClasses().that().resideInAPackage("..repository..")
                    .should().dependOnClassesThat().resideInAPackage("..controller..");

    @ArchTest
    public static final ArchRule shared_should_not_depend_on_innovation_or_evaluation =
            noClasses().that().resideInAPackage("fit.iuh.shared..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("fit.iuh.innovation..", "fit.iuh.evaluation..");

    @ArchTest
    public static final ArchRule innovation_should_not_depend_on_evaluation =
            noClasses().that().resideInAPackage("fit.iuh.innovation..")
                    .should().dependOnClassesThat()
                    .resideInAPackage("fit.iuh.evaluation..");

    @ArchTest
    public static final ArchRule evaluation_should_not_depend_on_innovation_internals =
            noClasses().that().resideInAPackage("fit.iuh.evaluation..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage("fit.iuh.innovation.controller..", "fit.iuh.innovation.service..impl..");

    @ArchTest
    public static final ArchRule evaluation_audit_should_be_independent =
            classes().that().resideInAPackage("fit.iuh.evaluation.audit..")
                    .should().onlyDependOnClassesThat()
                    .resideInAnyPackage("fit.iuh.evaluation.audit..", "java..", "jakarta..", "org.springframework..", "org.slf4j..", "lombok..", "org.hibernate..");
}
