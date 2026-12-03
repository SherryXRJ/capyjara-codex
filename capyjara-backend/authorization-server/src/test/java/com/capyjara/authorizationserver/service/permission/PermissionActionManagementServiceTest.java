package com.capyjara.authorizationserver.service.permission;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.capyjara.authorizationserver.dto.permission.PermissionActionRequests.*;
import com.capyjara.authorizationserver.entity.permission.SysPermissionActionEntity;
import com.capyjara.authorizationserver.exception.permission.PermissionActionApiErrorCodeEnum;
import com.capyjara.authorizationserver.exception.permission.PermissionActionApiException;
import com.capyjara.authorizationserver.mapper.permission.SysPermissionActionMapper;
import com.capyjara.common.security.LoginUser;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PermissionActionManagementServiceTest {
    private final SysPermissionActionMapper mapper = mock(SysPermissionActionMapper.class);
    private final PermissionActionManagementService service = new PermissionActionManagementService(mapper);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void logsWriteOnlyAfterTransactionCommit() {
        login();
        var logger = (ch.qos.logback.classic.Logger) org.slf4j.LoggerFactory
                .getLogger(PermissionActionManagementService.class);
        var appender = new ch.qos.logback.core.read.ListAppender<ch.qos.logback.classic.spi.ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            service.create(new CreatePermissionActionRequest("approve", "审核", null, 1));
            assertThat(appender.list).isEmpty();
            var callbacks = org.springframework.transaction.support.TransactionSynchronizationManager
                    .getSynchronizations();
            assertThat(callbacks).hasSize(1);
            callbacks.forEach(org.springframework.transaction.support.TransactionSynchronization::afterCommit);
            assertThat(appender.list).hasSize(1);
            assertThat(appender.list.getFirst().getFormattedMessage()).contains("created", "actorId=9");
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization();
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    void mapsFilteredPageAndTotals() {
        var query = new PermissionActionQuery();
        query.setPage(2);
        query.setSize(5);
        query.setActionCode(" CREATE ");
        query.setActionName(" 新增 ");
        var page = new Page<SysPermissionActionEntity>(2, 5, 11);
        page.setRecords(List.of(action("NO")));
        when(mapper.selectPageByCondition(any(), eq("create"), eq("新增"))).thenReturn(page);
        var result = service.list(query);
        assertThat(result.page()).isEqualTo(2);
        assertThat(result.pages()).isEqualTo(3);
        assertThat(result.total()).isEqualTo(11);
        assertThat(result.records()).hasSize(1);
    }

    @Test
    void createsNormalizedCustomActionWithAuditAndMapsUniqueConflict() {
        login();
        var request = new CreatePermissionActionRequest(" APPROVE ", " 审核 ", " 说明 ", 7);
        service.create(request);
        var captor = org.mockito.ArgumentCaptor.forClass(SysPermissionActionEntity.class);
        verify(mapper).insert(captor.capture());
        var saved = captor.getValue();
        assertThat(saved.getActionCode()).isEqualTo("approve");
        assertThat(saved.getBuiltInFlag()).isEqualTo("NO");
        assertThat(saved.getCreateBy()).isEqualTo(9);
        assertThat(saved.getDeleteFlag()).isEqualTo("NO");
        when(mapper.countByActionCode("approve", null)).thenReturn(1L);
        assertError(() -> service.create(request), PermissionActionApiErrorCodeEnum.ACTION_CODE_EXISTS);
    }

    @Test
    void updatesNullableDescriptionAndDeletesUnreferencedCustomAction() {
        login();
        when(mapper.selectActiveByIdForUpdate(3)).thenReturn(action("NO"));
        service.update(3, new UpdatePermissionActionRequest(" 审核 ", "  ", 8));
        verify(mapper).updateActionDetails(3, "审核", null, 8, 9);
        service.delete(3);
        verify(mapper).softDeleteById(3, 9);
    }

    @Test
    void refusesBuiltInChangesAndReferencedDeletion() {
        when(mapper.selectActiveByIdForUpdate(3)).thenReturn(action("YES"));
        assertError(() -> service.update(3, new UpdatePermissionActionRequest("修改", null, 1)),
                PermissionActionApiErrorCodeEnum.BUILT_IN_ACTION_IMMUTABLE);
        assertError(() -> service.delete(3), PermissionActionApiErrorCodeEnum.BUILT_IN_ACTION_IMMUTABLE);
        when(mapper.selectActiveByIdForUpdate(3)).thenReturn(action("NO"));
        when(mapper.countActiveMenuReferences(3)).thenReturn(1L);
        assertError(() -> service.delete(3), PermissionActionApiErrorCodeEnum.ACTION_IN_USE);
        verify(mapper, never()).softDeleteById(anyInt(), anyInt());
    }

    @Test
    void refusesMissingActionAndInvalidCode() {
        assertError(() -> service.get(404), PermissionActionApiErrorCodeEnum.ACTION_NOT_FOUND);
        assertError(() -> service.create(new CreatePermissionActionRequest("bad-code", "操作", null, 1)),
                PermissionActionApiErrorCodeEnum.INVALID_ACTION_CODE);
    }

    @Test
    void loadsXmlAndBindsDynamicFiltersAndNullableUpdates() throws Exception {
        var configuration = new Configuration();
        String resource = "mapper/permission/SysPermissionActionMapper.xml";
        try (var input = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertThat(input).isNotNull();
            new XMLMapperBuilder(input, configuration, resource, configuration.getSqlFragments()).parse();
        }
        String prefix = SysPermissionActionMapper.class.getName() + ".";
        var filtered = configuration.getMappedStatement(prefix + "selectPageByCondition")
                .getBoundSql(Map.of("actionCode", "create", "actionName", "新增"));
        assertThat(filtered.getSql()).contains("delete_flag = 'NO'", "action_code LIKE", "action_name LIKE", "ORDER BY");
        var empty = configuration.getMappedStatement(prefix + "selectPageByCondition")
                .getBoundSql(Map.of("actionCode", "", "actionName", ""));
        assertThat(empty.getSql()).doesNotContain("LIKE");
        var update = configuration.getMappedStatement(prefix + "updateActionDetails").getBoundSql(Map.of());
        assertThat(update.getSql()).contains("description = ?", "delete_flag = 'NO'");
        var delete = configuration.getMappedStatement(prefix + "softDeleteById").getBoundSql(Map.of());
        assertThat(delete.getSql()).contains("delete_flag = NULL", "delete_at = CURRENT_TIMESTAMP(3)");
    }

    private SysPermissionActionEntity action(String builtInFlag) {
        var entity = new SysPermissionActionEntity();
        entity.setId(3);
        entity.setActionCode("create");
        entity.setBuiltInFlag(builtInFlag);
        return entity;
    }

    private void login() {
        var user = new LoginUser(9, "WEB", "tester", "测试", null, Set.of(), Set.of());
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(user, null, List.of()));
    }

    private void assertError(Runnable call, PermissionActionApiErrorCodeEnum error) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(PermissionActionApiException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(error));
    }
}
