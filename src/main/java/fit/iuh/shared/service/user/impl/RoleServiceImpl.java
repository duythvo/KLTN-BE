package fit.iuh.shared.service.user.impl;

import fit.iuh.shared.dto.request.auth.RoleRequest;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.shared.dto.response.auth.RoleResponse;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.mapper.user.RoleMapper;
import fit.iuh.shared.repository.user.PermissionRepository;
import fit.iuh.shared.repository.user.RoleRepository;
import java.util.HashSet;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cài đặt {@link RoleService}. */
@Service
@Slf4j
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class RoleServiceImpl implements fit.iuh.shared.service.user.RoleService {
    RoleMapper roleMapper;
    RoleRepository roleRepository;
    PermissionRepository permissionRepository;

    @Override
    @CacheEvict(value = "roles", allEntries = true)
    public RoleResponse createRole(RoleRequest request) {
        Role role = roleMapper.toRole(request);

        var permissions = permissionRepository.findAllById(request.permissions());
        role.setPermissions(new HashSet<>(permissions));

        role = roleRepository.save(role);
        return roleMapper.toRoleResponse(role);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(
            value = "roles",
            key = "#keyword + ':' + #pageable.pageNumber + ':' + #pageable.pageSize")
    public PageResponse<RoleResponse> getRoles(String keyword, Pageable pageable) {
        var page = roleRepository.searchRoles(keyword, pageable).map(roleMapper::toRoleResponse);
        return PageResponse.from(page);
    }

    @Override
    @CacheEvict(value = "roles", allEntries = true)
    public void delete(String role) {
        roleRepository.deleteById(role);
    }
}
