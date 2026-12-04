package com.capyjara.authorizationserver.repository.menu;

import java.util.List;
import com.capyjara.authorizationserver.entity.menu.MenuActionRecord;
import com.capyjara.authorizationserver.mapper.menu.SysMenuMapper;
import com.capyjara.authorizationserver.mapper.menu.SysMenuActionMapper;
import com.capyjara.authorizationserver.mapper.permission.SysPermissionActionMapper;
import com.capyjara.authorizationserver.mapper.role.SysRoleMenuMapper;
import com.capyjara.authorizationserver.mapper.role.SysRoleMenuActionMapper;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MenuRepositoryTest {
    private final SysMenuActionMapper menuActions = mock(SysMenuActionMapper.class);
    private final SysRoleMenuActionMapper roleActions = mock(SysRoleMenuActionMapper.class);
    private final MenuRepository repository = new MenuRepository(mock(SysMenuMapper.class), menuActions,
            mock(SysPermissionActionMapper.class), mock(SysRoleMenuMapper.class), roleActions);

    @Test void unchangedSelectionKeepsIdsAndRoleGrants() {
        when(menuActions.selectByMenuId(2)).thenReturn(List.of(new MenuActionRecord(11,2,1)));
        repository.replaceActions(2,List.of(1),9);
        verify(menuActions,never()).insertAction(anyInt(),anyInt(),anyInt());
        verify(menuActions,never()).softDeleteByIds(anyInt(),anyList(),anyInt());
        verifyNoInteractions(roleActions);
    }

    @Test void removesOnlyCancelledGrantsAndAddsOnlyNewSelections() {
        when(menuActions.selectByMenuId(2)).thenReturn(List.of(new MenuActionRecord(11,2,1),new MenuActionRecord(12,2,2)));
        repository.replaceActions(2,List.of(1,3),9);
        var order = inOrder(roleActions,menuActions);
        order.verify(roleActions).softDeleteByMenuActionIds(List.of(12),9);
        order.verify(menuActions).softDeleteByIds(2,List.of(12),9);
        order.verify(menuActions).insertAction(2,3,9);
        verify(menuActions,never()).insertAction(2,1,9);
        verifyNoMoreInteractions(roleActions);
    }

    @Test void emptySelectionRevokesAllOldActionGrants() {
        when(menuActions.selectByMenuId(2)).thenReturn(List.of(new MenuActionRecord(11,2,1)));
        repository.replaceActions(2,List.of(),9);
        verify(roleActions).softDeleteByMenuActionIds(List.of(11),9);
        verify(menuActions).softDeleteByIds(2,List.of(11),9);
        verify(menuActions,never()).insertAction(anyInt(),anyInt(),anyInt());
    }

    @Test void emptyToEmptyDoesNotExecuteEmptyInClause() {
        when(menuActions.selectByMenuId(2)).thenReturn(List.of());
        repository.replaceActions(2,List.of(),9);
        verify(menuActions,never()).softDeleteByIds(anyInt(),anyList(),anyInt());
        verifyNoInteractions(roleActions);
    }

    @Test void readdingPreviouslyRemovedActionInsertsNewRelation() {
        when(menuActions.selectByMenuId(2)).thenReturn(List.of());
        repository.replaceActions(2,List.of(1),9);
        verify(menuActions).insertAction(2,1,9);
        verifyNoInteractions(roleActions);
    }
}
