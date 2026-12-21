package fit.iuh;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Bộ kiểm thử kiến trúc (Architecture Tests) bằng ArchUnit. Cưỡng chế ranh giới phân hệ: shared
 * không phụ thuộc innovation; phân hệ evaluation (EES) đã gỡ bỏ 2026-12-14.
 */
@AnalyzeClasses(
        packages = "fit.iuh",
        importOptions = {ImportOption.DoNotIncludeTests.class})
public class ArchitectureBoundaryTest {

    @ArchTest
    public static final ArchRule controllers_should_not_be_called_by_services =
            noClasses()
                    .that()
                    .resideInAnyPackage("..service..", "..repository..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAPackage("..controller..");

    @ArchTest
    public static final ArchRule repositories_should_not_depend_on_controllers =
            noClasses()
                    .that()
                    .resideInAPackage("..repository..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAPackage("..controller..");

    @ArchTest
    public static final ArchRule shared_should_not_depend_on_innovation =
            noClasses()
                    .that()
                    .resideInAPackage("fit.iuh.shared..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAPackage("fit.iuh.innovation..");

    /** Phân hệ Đánh giá viên chức đã gỡ: không được có mã nào quay lại package này. */
    @ArchTest
    public static final ArchRule nothing_depends_on_removed_evaluation_module =
            noClasses()
                    .that()
                    .resideInAPackage("fit.iuh..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAPackage("fit.iuh.evaluation..");
}
