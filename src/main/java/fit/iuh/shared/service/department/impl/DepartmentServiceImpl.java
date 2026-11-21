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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.domain.Pageable;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DepartmentServiceImpl implements DepartmentService {
    DepartmentRepository departmentRepository;
    fit.iuh.shared.repository.user.UserRepository userRepository;
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    org.springframework.context.ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional
    @CacheEvict(value = "departments", allEntries = true)
    public DepartmentResponse createDepartment(DepartmentRequest request) {
        validateDepartmentUniqueness(request.departmentName(), request.departmentCode(), null);

        Department department = Department.builder()
                .departmentName(request.departmentName())
                .departmentCode(request.departmentCode())
                .build();

        return toResponse(departmentRepository.save(department));
    }

    @Override
    @Transactional
    @CacheEvict(value = "departments", allEntries = true)
    public DepartmentResponse updateDepartment(String departmentId, DepartmentRequest request) {
        Department department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED));

        validateDepartmentUniqueness(request.departmentName(), request.departmentCode(), departmentId);

        department.setDepartmentName(request.departmentName());
        department.setDepartmentCode(request.departmentCode());

        return toResponse(departmentRepository.save(department));
    }

    /** Gán / bỏ trưởng đơn vị (userId null hoặc rỗng = bỏ). Trưởng đơn vị phải thuộc chính đơn vị đó. */
    @Override
    @Transactional
    @CacheEvict(value = "departments", allEntries = true)
    public DepartmentResponse setDepartmentHead(String departmentId, String userId) {
        Department department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED));
        if (userId == null || userId.isBlank()) {
            department.setHeadUserId(null);
        } else {
            User head = userRepository.findById(userId)
                    .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
            if (head.getDepartment() == null || !departmentId.equals(head.getDepartment().getId())) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Trưởng đơn vị phải là cán bộ thuộc chính đơn vị này.");
            }
            if (head.isDisabled()) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Tài khoản đã bị khóa, không thể gán làm trưởng đơn vị.");
            }
            boolean changed = !head.getId().equals(department.getHeadUserId());
            department.setHeadUserId(head.getId());
            if (changed && eventPublisher != null) {
                eventPublisher.publishEvent(fit.iuh.evaluation.event.NotifyEvent.toUsers(java.util.List.of(head.getId()),
                        "UNIT_HEAD_ASSIGNED", "Bạn được gán làm trưởng đơn vị: " + department.getDepartmentName(),
                        "Bạn duyệt hồ sơ tự đánh giá của cán bộ trong đơn vị và chủ trì bình xét thi đua của đơn vị.",
                        "/unit/staff-evaluations", null));
            }
        }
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
        Department department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED));
        return toResponse(department);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "departments", key = "'list:' + #keyword + ':' + #pageable.pageNumber + ':' + #pageable.pageSize")
    public PageResponse<DepartmentResponse> getDepartments(String keyword, Pageable pageable) {
        var page = departmentRepository.searchDepartments(keyword, pageable).map(this::toResponse);
        return PageResponse.from(page);
    }

    private void validateDepartmentUniqueness(String departmentName, String departmentCode, String departmentId) {
        boolean duplicateName = departmentRepository.existsByDepartmentName(departmentName)
                && departmentRepository.findAll().stream().anyMatch(department -> !department.getId().equals(departmentId)
                && departmentName.equalsIgnoreCase(department.getDepartmentName()));

        boolean duplicateCode = departmentRepository.existsByDepartmentCode(departmentCode)
                && departmentRepository.findAll().stream().anyMatch(department -> !department.getId().equals(departmentId)
                && departmentCode.equalsIgnoreCase(department.getDepartmentCode()));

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
                department.getHeadUserId() == null ? null
                        : userRepository.findById(department.getHeadUserId()).map(User::getFullName).orElse(null)
        );
    }
}
