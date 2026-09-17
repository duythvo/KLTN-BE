package fit.iuh.service.user.impl;

import fit.iuh.dto.request.auth.PermissionRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.auth.PermissionResponse;
import fit.iuh.entity.Permission;
import fit.iuh.mapper.user.PermissionMapper;
import fit.iuh.repository.user.PermissionRepository;
import fit.iuh.service.cache.RedisJsonCacheService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;

@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PermissionServiceImpl implements fit.iuh.service.user.PermissionService {
    PermissionRepository permissionRepository;
    PermissionMapper permissionMapper;
    RedisJsonCacheService cacheService;

    @Override
    public PermissionResponse createPermission(PermissionRequest request) {
        Permission permission = permissionMapper.toPermission(request);
        permission = permissionRepository.save(permission);
        cacheService.evictByPrefix("permissions:list:");
        return permissionMapper.toPermissionResponse(permission);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<PermissionResponse> getAllPermission(String keyword, Pageable pageable) {
        String cacheKey = "permissions:list:" + String.valueOf(keyword) + ":" + pageable.getPageNumber() + ":" + pageable.getPageSize();
        return cacheService.getPage(cacheKey, PermissionResponse.class)
                .orElseGet(() -> {
                    var page = permissionRepository.searchPermissions(keyword, pageable).map(permissionMapper::toPermissionResponse);
                    PageResponse<PermissionResponse> response = PageResponse.from(page);
                    cacheService.putPage(cacheKey, response, Duration.ofMinutes(10), PermissionResponse.class);
                    return response;
                });
    }

    @Override
    public void delete(String name) {
        permissionRepository.deleteById(name);
        cacheService.evictByPrefix("permissions:list:");
    }
}
