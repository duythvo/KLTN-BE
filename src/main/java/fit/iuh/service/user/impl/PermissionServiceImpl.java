package fit.iuh.service.user.impl;

import fit.iuh.dto.request.auth.PermissionRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.auth.PermissionResponse;
import fit.iuh.entity.Permission;
import fit.iuh.mapper.user.PermissionMapper;
import fit.iuh.repository.user.PermissionRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PermissionServiceImpl implements fit.iuh.service.user.PermissionService {
    PermissionRepository permissionRepository;
    PermissionMapper permissionMapper;

    @Override
    @CacheEvict(value = "permissions", allEntries = true)
    public PermissionResponse createPermission(PermissionRequest request) {
        Permission permission = permissionMapper.toPermission(request);
        permission = permissionRepository.save(permission);
        return permissionMapper.toPermissionResponse(permission);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = "permissions", key = "#keyword + ':' + #pageable.pageNumber + ':' + #pageable.pageSize")
    public PageResponse<PermissionResponse> getAllPermission(String keyword, Pageable pageable) {
        var page = permissionRepository.searchPermissions(keyword, pageable).map(permissionMapper::toPermissionResponse);
        return PageResponse.from(page);
    }

    @Override
    @CacheEvict(value = "permissions", allEntries = true)
    public void delete(String name) {
        permissionRepository.deleteById(name);
    }
}
