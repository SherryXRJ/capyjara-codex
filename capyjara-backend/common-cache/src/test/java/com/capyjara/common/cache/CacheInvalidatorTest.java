package com.capyjara.common.cache;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.alicp.jetcache.Cache;
import com.alicp.jetcache.CacheManager;
import com.alicp.jetcache.CacheResult;
import com.alicp.jetcache.CacheResultCode;
import com.alicp.jetcache.anno.support.ConfigMap;
import com.alicp.jetcache.anno.support.ConfigProvider;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class CacheInvalidatorTest {

    @Test
    void retriesReturnedFailuresAfterCommitWithoutFailingCommittedOperation() {
        Cache<String, Object> cache = mock(Cache.class);
        CacheManager manager = mock(CacheManager.class);
        when(manager.<String, Object>getCache("default", "example:")).thenReturn(cache);
        when(cache.REMOVE("key")).thenReturn(new CacheResult(CacheResultCode.FAIL, "test failure"));
        var invalidator = new CacheInvalidator(manager, mock(ConfigProvider.class), new ConfigMap());
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        try {
            invalidator.evictAfterCommit("example:", "key", "key");
            verifyNoInteractions(manager);
            assertThatCode(() -> TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit)).doesNotThrowAnyException();
            verify(cache, times(3)).REMOVE("key");
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    @Test
    void rollbackDoesNotEvict() {
        CacheManager manager = mock(CacheManager.class);
        var invalidator = new CacheInvalidator(manager, mock(ConfigProvider.class), new ConfigMap());
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        try {
            invalidator.evictAfterCommit("example:", "key");
            TransactionSynchronizationManager.getSynchronizations().forEach(callback ->
                    callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
            verifyNoInteractions(manager);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }
}
