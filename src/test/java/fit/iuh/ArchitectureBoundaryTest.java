package fit.iuh;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.stereotype.Service;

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

    /** Lớp cài đặt service (@Service) nằm trong package {@code impl} và đặt tên đuôi Impl. */
    @ArchTest
    public static final ArchRule services_live_in_impl_packages =
            classes()
                    .that()
                    .areAnnotatedWith(Service.class)
                    .should()
                    .resideInAPackage("..service..impl..")
                    .andShould()
                    .haveSimpleNameEndingWith("Impl");

    /** Mỗi lớp *ServiceImpl cài đặt một interface service (controller chỉ phụ thuộc interface). */
    @ArchTest
    public static final ArchRule service_impls_implement_an_interface =
            classes()
                    .that()
                    .haveSimpleNameEndingWith("ServiceImpl")
                    .should()
                    .implement(
                            com.tngtech.archunit.base.DescribedPredicate.describe(
                                    "một interface *Service",
                                    (com.tngtech.archunit.core.domain.JavaClass c) ->
                                            c.isInterface()
                                                    && c.getSimpleName().endsWith("Service")));

    /** Controller không phụ thuộc trực tiếp lớp cài đặt; chỉ dùng interface service. */
    @ArchTest
    public static final ArchRule controllers_do_not_depend_on_impls =
            noClasses()
                    .that()
                    .resideInAPackage("..controller..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAPackage("..service..impl..");
}
