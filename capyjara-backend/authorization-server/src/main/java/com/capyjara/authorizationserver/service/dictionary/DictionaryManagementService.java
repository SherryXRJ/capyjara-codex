package com.capyjara.authorizationserver.service.dictionary;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Pattern;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.capyjara.authorizationserver.exception.dictionary.DictionaryApiErrorCodeEnum;
import com.capyjara.authorizationserver.exception.dictionary.DictionaryApiException;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.CreateDictionaryTypeRequest;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.CreateDictionaryValueRequest;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.DictionaryTypeQuery;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.DictionaryValueQuery;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.UpdateDictionaryTypeRequest;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.UpdateDictionaryValueRequest;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryResponses.DictionaryTypeResponse;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryResponses.DictionaryValueResponse;
import com.capyjara.authorizationserver.entity.dictionary.SysDictTypeEntity;
import com.capyjara.authorizationserver.entity.dictionary.SysDictValueEntity;
import com.capyjara.authorizationserver.repository.dictionary.DictionaryRepository;
import com.capyjara.common.cache.CacheInvalidator;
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
public class DictionaryManagementService {

    private static final Logger logger = LoggerFactory.getLogger(DictionaryManagementService.class);

    private static final int MAX_CODE_LENGTH = 64;
    private static final Pattern DICTIONARY_CODE_PATTERN = Pattern.compile("[A-Z][A-Z0-9_]*");

    private final DictionaryRepository dictionaryRepository;
    private final CacheInvalidator cacheInvalidator;

    public DictionaryManagementService(
            DictionaryRepository dictionaryRepository,
            CacheInvalidator cacheInvalidator) {
        this.dictionaryRepository = dictionaryRepository;
        this.cacheInvalidator = cacheInvalidator;
    }

    public PageResult<DictionaryTypeResponse> listTypes(DictionaryTypeQuery query) {
        String dictCode = StringUtils.hasText(query.getDictCode())
                ? normalizeCode(query.getDictCode())
                : null;
        String dictName = StringUtils.hasText(query.getDictName())
                ? query.getDictName().trim()
                : null;
        Page<SysDictTypeEntity> result = dictionaryRepository.findTypes(
                query.getPage(), query.getSize(), dictCode, dictName);
        logger.debug("Dictionary types queried: page={}, size={}, total={}, returned={}",
                result.getCurrent(), result.getSize(), result.getTotal(), result.getRecords().size());
        return toPageResult(result, DictionaryTypeResponse::from);
    }

    public DictionaryTypeResponse getType(int dictTypeId) {
        return DictionaryTypeResponse.from(requireActiveType(dictTypeId));
    }

    @Transactional
    public DictionaryTypeResponse createType(CreateDictionaryTypeRequest request) {
        String dictCode = normalizeCode(request.dictCode());
        ensureTypeCodeAvailable(dictCode, null);

        LocalDateTime now = LocalDateTime.now();
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        SysDictTypeEntity entity = new SysDictTypeEntity();
        entity.setDictCode(dictCode);
        entity.setDictName(request.dictName().trim());
        entity.setDescription(normalizeOptionalText(request.description()));
        entity.setBuiltInFlag(YesNoFlagEnum.NO.code());
        entity.setCreateBy(actorId);
        entity.setCreateAt(now);
        entity.setUpdateBy(actorId);
        entity.setUpdateAt(now);
        entity.setDeleteFlag(DeleteFlagEnum.NOT_DELETED.code());

        executeUniqueWrite(() -> dictionaryRepository.insertType(entity),
                DictionaryApiErrorCodeEnum.DICTIONARY_TYPE_CODE_EXISTS);
        cacheInvalidator.evictAfterCommit(DictionaryCacheService.CACHE_NAME, dictCode);
        logAfterCommit(() -> logger.info("Dictionary type created: actorId={}, typeId={}",
                actorId, entity.getId()));
        return DictionaryTypeResponse.from(entity);
    }

    @Transactional
    public DictionaryTypeResponse updateType(int dictTypeId, UpdateDictionaryTypeRequest request) {
        SysDictTypeEntity current = requireActiveTypeForUpdate(dictTypeId);
        ensureMutable(current.getBuiltInFlag());

        String dictCode = normalizeCode(request.dictCode());
        ensureTypeCodeAvailable(dictCode, dictTypeId);
        int actorId = SecurityUtils.requireWebLoginUser().userId();

        executeUniqueWrite(() -> dictionaryRepository.updateType(
                        dictTypeId,
                        dictCode,
                        request.dictName().trim(),
                        normalizeOptionalText(request.description()),
                        actorId),
                DictionaryApiErrorCodeEnum.DICTIONARY_TYPE_CODE_EXISTS);
        cacheInvalidator.evictAfterCommit(DictionaryCacheService.CACHE_NAME, current.getDictCode(), dictCode);
        current.setDictCode(dictCode);
        current.setDictName(request.dictName().trim());
        current.setDescription(normalizeOptionalText(request.description()));
        logAfterCommit(() -> logger.info("Dictionary type updated: actorId={}, typeId={}", actorId, dictTypeId));
        return DictionaryTypeResponse.from(current);
    }

    @Transactional
    public void deleteType(int dictTypeId) {
        SysDictTypeEntity current = requireActiveTypeForUpdate(dictTypeId);
        ensureMutable(current.getBuiltInFlag());

        long activeValues = dictionaryRepository.countValuesForType(dictTypeId);
        if (activeValues > 0) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_TYPE_HAS_VALUES);
        }
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        dictionaryRepository.softDeleteType(dictTypeId, actorId);
        logAfterCommit(() -> logger.info("Dictionary type deleted: actorId={}, typeId={}", actorId, dictTypeId));
        cacheInvalidator.evictAfterCommit(DictionaryCacheService.CACHE_NAME, current.getDictCode());
    }

    public PageResult<DictionaryValueResponse> listValues(int dictTypeId, DictionaryValueQuery query) {
        requireActiveType(dictTypeId);

        String dictValue = StringUtils.hasText(query.getDictValue())
                ? normalizeCode(query.getDictValue())
                : null;
        String dictLabel = StringUtils.hasText(query.getDictLabel())
                ? query.getDictLabel().trim()
                : null;
        Page<SysDictValueEntity> result = dictionaryRepository.findValues(
                dictTypeId, query.getPage(), query.getSize(), dictValue, dictLabel);
        logger.debug("Dictionary values queried: typeId={}, page={}, size={}, total={}, returned={}",
                dictTypeId, result.getCurrent(), result.getSize(), result.getTotal(), result.getRecords().size());
        return toPageResult(result, DictionaryValueResponse::from);
    }

    public DictionaryValueResponse getValue(int dictTypeId, int dictValueId) {
        requireActiveType(dictTypeId);
        return DictionaryValueResponse.from(requireActiveValue(dictTypeId, dictValueId));
    }

    @Transactional
    public DictionaryValueResponse createValue(int dictTypeId, CreateDictionaryValueRequest request) {
        SysDictTypeEntity type = requireActiveTypeForUpdate(dictTypeId);
        String dictValue = normalizeCode(request.dictValue());
        ensureValueCodeAvailable(dictTypeId, dictValue, null);

        LocalDateTime now = LocalDateTime.now();
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        SysDictValueEntity entity = new SysDictValueEntity();
        entity.setDictTypeId(dictTypeId);
        entity.setDictValue(dictValue);
        entity.setDictLabel(request.dictLabel().trim());
        entity.setSortOrder(request.sortOrder());
        entity.setBuiltInFlag(YesNoFlagEnum.NO.code());
        entity.setCreateBy(actorId);
        entity.setCreateAt(now);
        entity.setUpdateBy(actorId);
        entity.setUpdateAt(now);
        entity.setDeleteFlag(DeleteFlagEnum.NOT_DELETED.code());

        executeUniqueWrite(() -> dictionaryRepository.insertValue(entity),
                DictionaryApiErrorCodeEnum.DICTIONARY_VALUE_EXISTS);
        cacheInvalidator.evictAfterCommit(DictionaryCacheService.CACHE_NAME, type.getDictCode());
        logAfterCommit(() -> logger.info("Dictionary value created: actorId={}, typeId={}, valueId={}",
                actorId, dictTypeId, entity.getId()));
        return DictionaryValueResponse.from(entity);
    }

    @Transactional
    public DictionaryValueResponse updateValue(
            int dictTypeId, int dictValueId, UpdateDictionaryValueRequest request) {
        SysDictTypeEntity type = requireActiveTypeForUpdate(dictTypeId);
        SysDictValueEntity current = requireActiveValueForUpdate(dictTypeId, dictValueId);
        ensureMutable(current.getBuiltInFlag());

        String dictValue = normalizeCode(request.dictValue());
        ensureValueCodeAvailable(dictTypeId, dictValue, dictValueId);

        int actorId = SecurityUtils.requireWebLoginUser().userId();
        executeUniqueWrite(() -> dictionaryRepository.updateValue(
                        dictTypeId,
                        dictValueId,
                        dictValue,
                        request.dictLabel().trim(),
                        request.sortOrder(),
                        actorId),
                DictionaryApiErrorCodeEnum.DICTIONARY_VALUE_EXISTS);
        cacheInvalidator.evictAfterCommit(DictionaryCacheService.CACHE_NAME, type.getDictCode());
        current.setDictValue(dictValue);
        current.setDictLabel(request.dictLabel().trim());
        current.setSortOrder(request.sortOrder());
        logAfterCommit(() -> logger.info("Dictionary value updated: actorId={}, typeId={}, valueId={}",
                actorId, dictTypeId, dictValueId));
        return DictionaryValueResponse.from(current);
    }

    @Transactional
    public void deleteValue(int dictTypeId, int dictValueId) {
        SysDictTypeEntity type = requireActiveTypeForUpdate(dictTypeId);
        SysDictValueEntity value = requireActiveValueForUpdate(dictTypeId, dictValueId);
        ensureMutable(value.getBuiltInFlag());
        int actorId = SecurityUtils.requireWebLoginUser().userId();
        dictionaryRepository.softDeleteValue(dictTypeId, dictValueId, actorId);
        logAfterCommit(() -> logger.info("Dictionary value deleted: actorId={}, typeId={}, valueId={}",
                actorId, dictTypeId, dictValueId));
        cacheInvalidator.evictAfterCommit(DictionaryCacheService.CACHE_NAME, type.getDictCode());
    }

    private SysDictTypeEntity requireActiveType(int dictTypeId) {
        SysDictTypeEntity entity = dictionaryRepository.findTypeById(dictTypeId);
        if (entity == null) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_TYPE_NOT_FOUND);
        }
        return entity;
    }

    private SysDictTypeEntity requireActiveTypeForUpdate(int dictTypeId) {
        SysDictTypeEntity entity = dictionaryRepository.findTypeForUpdate(dictTypeId);
        if (entity == null) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_TYPE_NOT_FOUND);
        }
        return entity;
    }

    private SysDictValueEntity requireActiveValue(int dictTypeId, int dictValueId) {
        SysDictValueEntity entity = dictionaryRepository.findValue(dictTypeId, dictValueId);
        if (entity == null) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_VALUE_NOT_FOUND);
        }
        return entity;
    }

    private SysDictValueEntity requireActiveValueForUpdate(int dictTypeId, int dictValueId) {
        SysDictValueEntity entity = dictionaryRepository.findValueForUpdate(dictTypeId, dictValueId);
        if (entity == null) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_VALUE_NOT_FOUND);
        }
        return entity;
    }

    private void ensureTypeCodeAvailable(String dictCode, Integer excludedTypeId) {
        if (dictionaryRepository.countTypesByCode(dictCode, excludedTypeId) > 0) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_TYPE_CODE_EXISTS);
        }
    }

    private void ensureValueCodeAvailable(int dictTypeId, String dictValue, Integer excludedValueId) {
        if (dictionaryRepository.countValuesByCode(dictTypeId, dictValue, excludedValueId) > 0) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_VALUE_EXISTS);
        }
    }

    private void ensureMutable(String builtInFlag) {
        if (YesNoFlagEnum.YES.code().equals(builtInFlag)) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.BUILT_IN_DICTIONARY_IMMUTABLE);
        }
    }

    private static <T, R> PageResult<R> toPageResult(Page<T> page, Function<T, R> converter) {
        return PageResult.of(page.getCurrent(), Math.toIntExact(page.getSize()), page.getTotal(),
                page.getRecords().stream().map(converter).toList());
    }

    private static void executeUniqueWrite(Runnable write, DictionaryApiErrorCodeEnum duplicateCode) {
        try {
            write.run();
        } catch (DuplicateKeyException exception) {
            throw new DictionaryApiException(duplicateCode);
        }
    }

    private String normalizeCode(String value) {
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > MAX_CODE_LENGTH || !DICTIONARY_CODE_PATTERN.matcher(normalized).matches()) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.INVALID_DICTIONARY_CODE);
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
        return value == null ? null : value.trim();
    }

}
