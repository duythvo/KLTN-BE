package fit.iuh.service.user.impl;

import fit.iuh.dto.request.auth.RoleRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.auth.RoleResponse;
import fit.iuh.entity.Role;
import fit.iuh.mapper.user.RoleMapper;
import fit.iuh.repository.user.PermissionRepository;
import fit.iuh.repository.user.RoleRepository;
import fit.iuh.service.cache.RedisJsonCacheService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.HashSet;

@Service
@Slf4j
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RoleServiceImpl implements fit.iuh.service.user.RoleService {
    RoleMapper roleMapper;
    RoleRepository roleRepository;
    PermissionRepository permissionRepository;
    RedisJsonCacheService cacheService;

    @Override
    public RoleResponse createRole(RoleRequest request) {
        Role role = roleMapper.toRole(request);

        var permissions = permissionRepository.findAllById(request.permissions());
        role.setPermissions(new HashSet<>(permissions));

        role = roleRepository.save(role);
        cacheService.evictByPrefix("roles:list:");
        return roleMapper.toRoleResponse(role);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<RoleResponse> getRoles(String keyword, Pageable pageable) {
        String cacheKey = "roles:list:" + String.valueOf(keyword) + ":" + pageable.getPageNumber() + ":" + pageable.getPageSize();
        return cacheService.getPage(cacheKey, RoleResponse.class)
                .orElseGet(() -> {
                    var page = roleRepository.searchRoles(keyword, pageable).map(roleMapper::toRoleResponse);
                    PageResponse<RoleResponse> response = PageResponse.from(page);
                    cacheService.putPage(cacheKey, response, Duration.ofMinutes(10), RoleResponse.class);
                    return response;
                });
    }

    @Override
    public void delete(String role) {
        roleRepository.deleteById(role);
        cacheService.evictByPrefix("roles:list:");
    }
}