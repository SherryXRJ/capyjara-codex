package com.capyjara.authorizationserver.service.permission;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.capyjara.authorizationserver.dto.permission.PermissionActionRequests.CreatePermissionActionRequest;
import com.capyjara.authorizationserver.dto.permission.PermissionActionRequests.PermissionActionQuery;
import com.capyjara.authorizationserver.dto.permission.PermissionActionRequests.UpdatePermissionActionRequest;
import com.capyjara.authorizationserver.dto.permission.PermissionActionResponses.PermissionActionResponse;
import com.capyjara.authorizationserver.entity.permission.SysPermissionActionEntity;
import com.capyjara.authorizationserver.exception.permission.PermissionActionApiErrorCodeEnum;
import com.capyjara.authorizationserver.exception.permission.PermissionActionApiException;
import com.capyjara.authorizationserver.mapper.permission.SysPermissionActionMapper;
import com.capyjara.common.core.enums.DeleteFlagEnum;
import com.capyjara.common.core.enums.YesNoFlagEnum;
import com.capyjara.common.security.SecurityUtils;
import com.capyjara.common.web.api.page.PageResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class PermissionActionManagementService {

    private static final Logger logger = LoggerFactory.getLogger(PermissionActionManagementService.class);

    private static final Pattern ACTION_CODE_PATTERN = Pattern.compile("[a-z][a-z0-9_]*");

    private final SysPermissionActionMapper permissionActionMapper;

    public PermissionActionManagementService(SysPermissionActionMapper permissionActionMapper) {
        this.permissionActionMapper = permissionActionMapper;
    }

    public PageResult<PermissionActionResponse> list(PermissionActionQuery query) {
        String actionCode = StringUtils.hasText(query.getActionCode())
                ? query.getActionCode().trim().toLowerCase(Locale.ROOT)
                : null;
        String actionName = StringUtils.hasText(query.getActionName())
                ? query.getActionName().trim()
                : null;
        IPage<SysPermissionActionEntity> result = permissionActionMapper.selectPageByCondition(
                new Page<>(query.getPage(), query.getSize()), actionCode, actionName);
        List<PermissionActionResponse> records = result.getRecords().stream()
                .map(PermissionActionResponse::from)
                .toList();
        logger.debug("Permission actions queried: page={}, size={}, total={}, returned={}",
                result.getCurrent(), result.getSize(), result.getTotal(), records.size());
        return PageResult.of(result.getCurrent(), (int) result.getSize(), result.getTotal(), records);
    }

    public PermissionActionResponse get(int actionId) {
        return PermissionActionResponse.from(requireActive(actionId));
    }

    @Transactional
    public PermissionActionResponse create(CreatePermissionActionRequest request) {
        String actionCode = normalizeActionCode(request.actionCode());
        if (permissionActionMapper.countByActionCode(actionCode, null) > 0) {
            throw new PermissionActionApiException(PermissionActionApiErrorCodeEnum.ACTION_CODE_EXISTS);
        }

        int actorId = SecurityUtils.requireWebLoginUser().userId();
        SysPermissionActionEntity entity = new SysPermissionActionEntity();
        entity.setActionCode(actionCode);
        entity.setActionName(request.actionName().trim());
        entity.setDescription(normalizeOptionalText(request.description()));
        entity.setSortOrder(request.sortOrder());
        entity.setBuiltInFlag(YesNoFlagEnum.NO.code());
        entity.setCreateBy(actorId);
        entity.setCreateAt(LocalDateTime.now());
        entity.setUpdateBy(actorId);
        entity.setUpdateAt(entity.getCreateAt());
        entity.setDeleteFlag(DeleteFlagEnum.NOT_DELETED.code());
        try {
            permissionActionMapper.insert(entity);
        } catch (DuplicateKeyException exception) {
            throw new PermissionActionApiException(PermissionActionApiErrorCodeEnum.ACTION_CODE_EXISTS);
        }
        logAfterCommit(() -> logger.info("Permission action created: actorId={}, actionId={}",
                actorId, entity.getId()));
        return PermissionActionResponse.from(entity);
    }

    @Transactional
    public PermissionActionResponse update(int actionId, UpdatePermissionActionRequest request) {
        SysPermissionActionEntity current = requireActiveForUpdate(actionId);
        ensureMutable(current);
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        permissionActionMapper.updateActionDetails(
                actionId,
                request.actionName().trim(),
                normalizeOptionalText(request.description()),
                request.sortOrder(),
                actorId);
        current.setActionName(request.actionName().trim());
        current.setDescription(normalizeOptionalText(request.description()));
        current.setSortOrder(request.sortOrder());
        logAfterCommit(() -> logger.info("Permission action updated: actorId={}, actionId={}", actorId, actionId));
        return PermissionActionResponse.from(current);
    }

    @Transactional
    public void delete(int actionId) {
        SysPermissionActionEntity current = requireActiveForUpdate(actionId);
        ensureMutable(current);
        if (permissionActionMapper.countActiveMenuReferences(actionId) > 0) {
            throw new PermissionActionApiException(PermissionActionApiErrorCodeEnum.ACTION_IN_USE);
        }
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        permissionActionMapper.softDeleteById(actionId, actorId);
        logAfterCommit(() -> logger.info("Permission action deleted: actorId={}, actionId={}", actorId, actionId));
    }

    private SysPermissionActionEntity requireActive(int actionId) {
        SysPermissionActionEntity entity = permissionActionMapper.selectById(actionId);
        if (entity == null) {
            throw new PermissionActionApiException(PermissionActionApiErrorCodeEnum.ACTION_NOT_FOUND);
        }
        return entity;
    }

    private SysPermissionActionEntity requireActiveForUpdate(int actionId) {
        SysPermissionActionEntity entity = permissionActionMapper.selectActiveByIdForUpdate(actionId);
        if (entity == null) {
            throw new PermissionActionApiException(PermissionActionApiErrorCodeEnum.ACTION_NOT_FOUND);
        }
        return entity;
    }

    private void ensureMutable(SysPermissionActionEntity entity) {
        if (YesNoFlagEnum.YES.code().equals(entity.getBuiltInFlag())) {
            throw new PermissionActionApiException(PermissionActionApiErrorCodeEnum.BUILT_IN_ACTION_IMMUTABLE);
        }
    }

    private String normalizeActionCode(String actionCode) {
        String normalized = actionCode.trim().toLowerCase(Locale.ROOT);
        if (!ACTION_CODE_PATTERN.matcher(normalized).matches()) {
            throw new PermissionActionApiException(PermissionActionApiErrorCodeEnum.INVALID_ACTION_CODE);
        }
        return normalized;
    }

    private static void logAfterCommit(Runnable log) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                log.run();
            }
        });
    }

    private String normalizeOptionalText(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
