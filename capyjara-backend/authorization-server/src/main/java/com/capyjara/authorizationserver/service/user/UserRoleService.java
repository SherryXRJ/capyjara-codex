package com.capyjara.authorizationserver.service.user;

import java.util.HashSet;
import java.util.List;

import com.capyjara.authorizationserver.exception.user.UserRoleApiErrorCodeEnum;
import com.capyjara.authorizationserver.exception.user.UserRoleApiException;
import com.capyjara.authorizationserver.repository.user.UserRoleRepository;
import com.capyjara.common.core.enums.EnableStatusEnum;
import com.capyjara.common.core.enums.UserTypeEnum;
import com.capyjara.common.security.SecurityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserRoleService {
    private static final Logger logger = LoggerFactory.getLogger(UserRoleService.class);
    private final UserRoleRepository repository;

    public UserRoleService(UserRoleRepository repository) {
        this.repository = repository;
    }

    public List<Integer> getRoleIds(int userId) {
        SecurityUtils.requireWebLoginUser();
        if (!repository.existsWebUser(userId)) {
            throw new UserRoleApiException(UserRoleApiErrorCodeEnum.USER_NOT_FOUND);
        }
        return List.copyOf(repository.findRoleIds(userId));
    }

    @Transactional
    public void assignRoles(int userId, List<Integer> roleIds) {
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        if (new HashSet<>(roleIds).size() != roleIds.size()) {
            throw new UserRoleApiException(UserRoleApiErrorCodeEnum.DUPLICATE_ROLE_SELECTION);
        }
        // Ordinary user UPDATE coordinates whole-selection saves without a locking SELECT or a version check.
        if (repository.touchWebUser(userId, actorId) == 0) {
            throw new UserRoleApiException(UserRoleApiErrorCodeEnum.USER_NOT_FOUND);
        }
        var current = new HashSet<>(repository.findRoleIds(userId));
        var selectedRoles = repository.findRoles(roleIds);
        if (selectedRoles.size() != roleIds.size()
                || selectedRoles.stream().anyMatch(role -> !UserTypeEnum.WEB.code().equals(role.getUserType()))) {
            throw new UserRoleApiException(UserRoleApiErrorCodeEnum.INVALID_USER_ROLE);
        }
        if (selectedRoles.stream().anyMatch(role -> !current.contains(role.getId())
                && !EnableStatusEnum.ENABLED.code().equals(role.getRoleStatus()))) {
            throw new UserRoleApiException(UserRoleApiErrorCodeEnum.ROLE_DISABLED);
        }
        var selected = new HashSet<>(roleIds);
        var removed = current.stream().filter(id -> !selected.contains(id)).sorted().toList();
        var added = roleIds.stream().filter(id -> !current.contains(id)).sorted().toList();
        repository.updateAssignments(userId, removed, added, actorId);
        logger.info("User role assignment executed: actorId={}, userId={}, added={}, removed={}",
                actorId, userId, added.size(), removed.size());
    }
}
