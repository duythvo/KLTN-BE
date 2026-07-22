package fit.iuh.service.department.impl;

import fit.iuh.dto.request.department.DepartmentRequest;
import fit.iuh.dto.response.DepartmentResponse;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.entity.Department;
import fit.iuh.exception.AppException;
import fit.iuh.exception.ErrorCode;
import fit.iuh.repository.department.DepartmentRepository;
import fit.iuh.service.cache.RedisJsonCacheService;
import fit.iuh.service.department.DepartmentService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.data.domain.Pageable;

import java.time.Duration;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class DepartmentServiceImpl implements DepartmentService {
    DepartmentRepository departmentRepository;
    RedisJsonCacheService cacheService;

    @Override
    @Transactional
    public DepartmentResponse createDepartment(DepartmentRequest request) {
        validateDepartmentUniqueness(request.departmentName(), request.departmentCode(), null);

        Department department = Department.builder()
                .departmentName(request.departmentName())
                .departmentCode(request.departmentCode())
                .build();

        cacheService.evictByPrefix("departments:list:");
        cacheService.evictByPrefix("department:detail:");
        return toResponse(departmentRepository.save(department));
    }

    @Override
    @Transactional
    public DepartmentResponse updateDepartment(String departmentId, DepartmentRequest request) {
        Department department = departmentRepository.findById(departmentId)
                .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED));

        validateDepartmentUniqueness(request.departmentName(), request.departmentCode(), departmentId);

        department.setDepartmentName(request.departmentName());
        department.setDepartmentCode(request.departmentCode());

        cacheService.evictByPrefix("departments:list:");
        cacheService.evictByPrefix("department:detail:");
        return toResponse(departmentRepository.save(department));
    }

    @Override
    @Transactional
    public void deleteDepartment(String departmentId) {
        if (!departmentRepository.existsById(departmentId)) {
            throw new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED);
        }
        departmentRepository.deleteById(departmentId);
        cacheService.evictByPrefix("departments:list:");
        cacheService.evictByPrefix("department:detail:");
    }

    @Override
    @Transactional(readOnly = true)
    public DepartmentResponse getDepartment(String departmentId) {
        String cacheKey = "department:detail:" + departmentId;
        return cacheService.get(cacheKey, DepartmentResponse.class)
                .orElseGet(() -> {
                    Department department = departmentRepository.findById(departmentId)
                            .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED));
                    DepartmentResponse response = toResponse(department);
                    cacheService.put(cacheKey, response, Duration.ofMinutes(10));
                    return response;
                });
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DepartmentResponse> getDepartments(String keyword, Pageable pageable) {
        String cacheKey = "departments:list:" + String.valueOf(keyword) + ":" + pageable.getPageNumber() + ":" + pageable.getPageSize();
        return cacheService.getPage(cacheKey, DepartmentResponse.class)
                .orElseGet(() -> {
                    var page = departmentRepository.searchDepartments(keyword, pageable).map(this::toResponse);
                    PageResponse<DepartmentResponse> response = PageResponse.from(page);
                    cacheService.putPage(cacheKey, response, Duration.ofMinutes(10), DepartmentResponse.class);
                    return response;
                });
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
                department.getCouncils() == null ? 0L : department.getCouncils().size()
        );
    }
}