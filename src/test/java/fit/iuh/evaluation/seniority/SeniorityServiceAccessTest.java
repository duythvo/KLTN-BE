package fit.iuh.evaluation.seniority;

import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.PartyCellRepository;
import fit.iuh.evaluation.seniority.dto.ServicePeriodDto;
import fit.iuh.evaluation.seniority.repository.ServicePeriodRepository;
import fit.iuh.evaluation.seniority.service.impl.SeniorityServiceImpl;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Trưởng khoa chỉ thêm giai đoạn công tác cho cán bộ thuộc đơn vị mình. */
class SeniorityServiceAccessTest {
    final UserRepository users = mock(UserRepository.class);
    final ServicePeriodRepository periods = mock(ServicePeriodRepository.class);
    final SeniorityServiceImpl service = new SeniorityServiceImpl(periods, users,
            new EvaluationAccessPolicy(mock(PartyCellRepository.class), users));

    final Department cntt = Department.builder().id("CNTT").build();
    final Department kt = Department.builder().id("KT").build();
    final User head = User.builder().id("u-head").personalId("truongkhoa").department(cntt).build();
    final User sameUnit = User.builder().id("u-1").personalId("gv1").department(cntt).build();
    final User otherUnit = User.builder().id("u-2").personalId("gv2").department(kt).build();

    void login(String personalId, String role) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(personalId, "x", role));
        for (User u : new User[]{head, sameUnit, otherUnit}) {
            when(users.findById(u.getId())).thenReturn(Optional.of(u));
            when(users.findByPersonalId(u.getPersonalId())).thenReturn(Optional.of(u));
        }
        when(periods.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void unitHeadIsLimitedToOwnUnit() {
        login("truongkhoa", "ROLE_QUAN_TRI_VIEN_KHOA");
        assertNotNull(service.addServicePeriod(ServicePeriodDto.builder().userId("u-1").startDate("2020-01-01").build(), "truongkhoa"));
        assertThrows(AppException.class,
                () -> service.addServicePeriod(ServicePeriodDto.builder().userId("u-2").startDate("2020-01-01").build(), "truongkhoa"));
        verify(periods, times(1)).save(any());
    }

    @Test
    void schoolRoleMayAddForAnyUnit() {
        login("tchc", "ROLE_ADMIN_TCHC");
        assertNotNull(service.addServicePeriod(ServicePeriodDto.builder().userId("u-2").startDate("2020-01-01").build(), "tchc"));
    }
}
