package fit.iuh.shared.service.department.impl;

import fit.iuh.shared.dto.request.department.DepartmentRequest;
import fit.iuh.shared.dto.response.DepartmentResponse;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.service.department.DepartmentService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cài đặt {@link DepartmentService}. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DepartmentServiceImpl implements DepartmentService {
    DepartmentRepository departmentRepository;
    fit.iuh.shared.repository.user.UserRepository userRepository;

    @Override
    @Transactional
    @CacheEvict(value = "departments", allEntries = true)
    public DepartmentResponse createDepartment(DepartmentRequest request) {
        validateDepartmentUniqueness(request.departmentName(), request.departmentCode(), null);

        Department department =
                Department.builder()
                        .departmentName(request.departmentName())
                        .departmentCode(request.departmentCode())
                        .build();

        return toResponse(departmentRepository.save(department));
    }

    @Override
    @Transactional
    @CacheEvict(value = "departments", allEntries = true)
    public DepartmentResponse updateDepartment(String departmentId, DepartmentRequest request) {
        Department department =
                departmentRepository
                        .findById(departmentId)
                        .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED));

        validateDepartmentUniqueness(
                request.departmentName(), request.departmentCode(), departmentId);

        department.setDepartmentName(request.departmentName());
        department.setDepartmentCode(request.departmentCode());

        return toResponse(departmentRepository.save(department));
    }

    @Override
    @Transactional
    @CacheEvict(value = "departments", allEntries = true)
    public void deleteDepartment(String departmentId) {
        if (!departmentRepository.existsById(departmentId)) {
            throw new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED);
        }
        departmentRepository.deleteById(departmentId);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "departments", key = "'detail:' + #departmentId")
    public DepartmentResponse getDepartment(String departmentId) {
        Department department =
                departmentRepository
                        .findById(departmentId)
                        .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED));
        return toResponse(department);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(
            value = "departments",
            key = "'list:' + #keyword + ':' + #pageable.pageNumber + ':' + #pageable.pageSize")
    public PageResponse<DepartmentResponse> getDepartments(String keyword, Pageable pageable) {
        var page = departmentRepository.searchDepartments(keyword, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    private void validateDepartmentUniqueness(
            String departmentName, String departmentCode, String departmentId) {
        boolean duplicateName =
                departmentRepository.existsByDepartmentName(departmentName)
                        && departmentRepository.findAll().stream()
                                .anyMatch(
                                        department ->
                                                !department.getId().equals(departmentId)
                                                        && departmentName.equalsIgnoreCase(
                                                                department.getDepartmentName()));

        boolean duplicateCode =
                departmentRepository.existsByDepartmentCode(departmentCode)
                        && departmentRepository.findAll().stream()
                                .anyMatch(
                                        department ->
                                                !department.getId().equals(departmentId)
                                                        && departmentCode.equalsIgnoreCase(
                                                                department.getDepartmentCode()));

        if (duplicateName || duplicateCode) {
            throw new AppException(ErrorCode.DEPARTMENT_EXISTED);
        }
    }

    private DepartmentResponse toResponse(Department department) {
        return new DepartmentResponse(
                department.getId(),
                department.getDepartmentName(),
                department.getDepartmentCode(),
                department.getUsers() == null ? 0L : department.getUsers().size(),
                0L,
                department.getHeadUserId(),
                department.getHeadUserId() == null
                        ? null
                        : userRepository
                                .findById(department.getHeadUserId())
                                .map(User::getFullName)
                                .orElse(null));
    }
}
