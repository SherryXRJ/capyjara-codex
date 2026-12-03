package com.capyjara.authorizationserver.service.dictionary;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Pattern;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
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
import com.capyjara.authorizationserver.mapper.dictionary.SysDictTypeMapper;
import com.capyjara.authorizationserver.mapper.dictionary.SysDictValueMapper;
import com.capyjara.common.cache.CacheInvalidator;
import com.capyjara.common.core.enums.YesNoFlagEnum;
import com.capyjara.common.core.enums.DeleteFlagEnum;
import com.capyjara.common.security.SecurityUtils;
import com.capyjara.common.web.api.page.PageResult;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class DictionaryManagementService {

    private static final int MAX_CODE_LENGTH = 64;
    private static final Pattern DICTIONARY_CODE_PATTERN = Pattern.compile("[A-Z][A-Z0-9_]*");

    private final SysDictTypeMapper dictTypeMapper;
    private final SysDictValueMapper dictValueMapper;
    private final DictionaryValueReferenceChecker valueReferenceChecker;
    private final CacheInvalidator cacheInvalidator;

    public DictionaryManagementService(
            SysDictTypeMapper dictTypeMapper,
            SysDictValueMapper dictValueMapper,
            DictionaryValueReferenceChecker valueReferenceChecker,
            CacheInvalidator cacheInvalidator) {
        this.dictTypeMapper = dictTypeMapper;
        this.dictValueMapper = dictValueMapper;
        this.valueReferenceChecker = valueReferenceChecker;
        this.cacheInvalidator = cacheInvalidator;
    }

    public PageResult<DictionaryTypeResponse> listTypes(DictionaryTypeQuery query) {
        LambdaQueryWrapper<SysDictTypeEntity> queryWrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getDictCode())) {
            queryWrapper.like(SysDictTypeEntity::getDictCode, normalizeCode(query.getDictCode()));
        }
        if (StringUtils.hasText(query.getDictName())) {
            queryWrapper.like(SysDictTypeEntity::getDictName, query.getDictName().trim());
        }
        queryWrapper.orderByAsc(SysDictTypeEntity::getDictCode);

        IPage<SysDictTypeEntity> result = dictTypeMapper.selectPage(
                new Page<>(query.getPage(), query.getSize()), queryWrapper);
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

        executeUniqueWrite(() -> dictTypeMapper.insert(entity),
                DictionaryApiErrorCodeEnum.DICTIONARY_TYPE_CODE_EXISTS);
        cacheInvalidator.evictAfterCommit(DictionaryCacheService.CACHE_NAME, dictCode);
        return DictionaryTypeResponse.from(entity);
    }

    @Transactional
    public DictionaryTypeResponse updateType(int dictTypeId, UpdateDictionaryTypeRequest request) {
        SysDictTypeEntity current = requireActiveTypeForUpdate(dictTypeId);
        ensureMutable(current.getBuiltInFlag());

        String dictCode = normalizeCode(request.dictCode());
        ensureTypeCodeAvailable(dictCode, dictTypeId);
        int actorId = SecurityUtils.requireWebLoginUser().userId();

        executeUniqueWrite(() -> dictTypeMapper.update(
                null,
                new LambdaUpdateWrapper<SysDictTypeEntity>()
                        .eq(SysDictTypeEntity::getId, dictTypeId)
                        .set(SysDictTypeEntity::getDictCode, dictCode)
                        .set(SysDictTypeEntity::getDictName, request.dictName().trim())
                        .set(SysDictTypeEntity::getDescription, normalizeOptionalText(request.description()))
                        .set(SysDictTypeEntity::getUpdateBy, actorId)
                        .set(SysDictTypeEntity::getUpdateAt, LocalDateTime.now())),
                DictionaryApiErrorCodeEnum.DICTIONARY_TYPE_CODE_EXISTS);
        cacheInvalidator.evictAfterCommit(DictionaryCacheService.CACHE_NAME, current.getDictCode(), dictCode);
        current.setDictCode(dictCode);
        current.setDictName(request.dictName().trim());
        current.setDescription(normalizeOptionalText(request.description()));
        return DictionaryTypeResponse.from(current);
    }

    @Transactional
    public void deleteType(int dictTypeId) {
        SysDictTypeEntity current = requireActiveTypeForUpdate(dictTypeId);
        ensureMutable(current.getBuiltInFlag());

        Long activeValues = dictValueMapper.selectCount(new LambdaQueryWrapper<SysDictValueEntity>()
                .eq(SysDictValueEntity::getDictTypeId, dictTypeId));
        if (activeValues > 0) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_TYPE_HAS_VALUES);
        }
        dictTypeMapper.softDeleteById(dictTypeId, SecurityUtils.requireWebLoginUser().userId());
        cacheInvalidator.evictAfterCommit(DictionaryCacheService.CACHE_NAME, current.getDictCode());
    }

    public PageResult<DictionaryValueResponse> listValues(int dictTypeId, DictionaryValueQuery query) {
        requireActiveType(dictTypeId);

        LambdaQueryWrapper<SysDictValueEntity> queryWrapper = new LambdaQueryWrapper<SysDictValueEntity>()
                .eq(SysDictValueEntity::getDictTypeId, dictTypeId);
        if (StringUtils.hasText(query.getDictValue())) {
            queryWrapper.like(SysDictValueEntity::getDictValue, normalizeCode(query.getDictValue()));
        }
        if (StringUtils.hasText(query.getDictLabel())) {
            queryWrapper.like(SysDictValueEntity::getDictLabel, query.getDictLabel().trim());
        }
        queryWrapper.orderByAsc(SysDictValueEntity::getSortOrder).orderByAsc(SysDictValueEntity::getId);

        IPage<SysDictValueEntity> result = dictValueMapper.selectPage(
                new Page<>(query.getPage(), query.getSize()), queryWrapper);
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

        executeUniqueWrite(() -> dictValueMapper.insert(entity),
                DictionaryApiErrorCodeEnum.DICTIONARY_VALUE_EXISTS);
        cacheInvalidator.evictAfterCommit(DictionaryCacheService.CACHE_NAME, type.getDictCode());
        return DictionaryValueResponse.from(entity);
    }

    @Transactional
    public DictionaryValueResponse updateValue(
            int dictTypeId, int dictValueId, UpdateDictionaryValueRequest request) {
        SysDictTypeEntity type = requireActiveTypeForUpdate(dictTypeId);
        SysDictValueEntity current = requireActiveValueForUpdate(dictTypeId, dictValueId);
        ensureMutable(current.getBuiltInFlag());

        String dictValue = normalizeCode(request.dictValue());
        if (!dictValue.equals(current.getDictValue())
                && valueReferenceChecker.isReferenced(type.getDictCode(), current.getDictValue())) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_VALUE_IN_USE);
        }
        ensureValueCodeAvailable(dictTypeId, dictValue, dictValueId);

        executeUniqueWrite(() -> dictValueMapper.update(
                null,
                new LambdaUpdateWrapper<SysDictValueEntity>()
                        .eq(SysDictValueEntity::getId, dictValueId)
                        .eq(SysDictValueEntity::getDictTypeId, dictTypeId)
                        .set(SysDictValueEntity::getDictValue, dictValue)
                        .set(SysDictValueEntity::getDictLabel, request.dictLabel().trim())
                        .set(SysDictValueEntity::getSortOrder, request.sortOrder())
                        .set(SysDictValueEntity::getUpdateBy, SecurityUtils.requireWebLoginUser().userId())
                        .set(SysDictValueEntity::getUpdateAt, LocalDateTime.now())),
                DictionaryApiErrorCodeEnum.DICTIONARY_VALUE_EXISTS);
        cacheInvalidator.evictAfterCommit(DictionaryCacheService.CACHE_NAME, type.getDictCode());
        current.setDictValue(dictValue);
        current.setDictLabel(request.dictLabel().trim());
        current.setSortOrder(request.sortOrder());
        return DictionaryValueResponse.from(current);
    }

    @Transactional
    public void deleteValue(int dictTypeId, int dictValueId) {
        SysDictTypeEntity type = requireActiveTypeForUpdate(dictTypeId);
        SysDictValueEntity value = requireActiveValueForUpdate(dictTypeId, dictValueId);
        ensureMutable(value.getBuiltInFlag());
        if (valueReferenceChecker.isReferenced(type.getDictCode(), value.getDictValue())) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_VALUE_IN_USE);
        }
        dictValueMapper.softDeleteById(dictValueId, dictTypeId, SecurityUtils.requireWebLoginUser().userId());
        cacheInvalidator.evictAfterCommit(DictionaryCacheService.CACHE_NAME, type.getDictCode());
    }

    private SysDictTypeEntity requireActiveType(int dictTypeId) {
        SysDictTypeEntity entity = dictTypeMapper.selectById(dictTypeId);
        if (entity == null) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_TYPE_NOT_FOUND);
        }
        return entity;
    }

    private SysDictTypeEntity requireActiveTypeForUpdate(int dictTypeId) {
        SysDictTypeEntity entity = dictTypeMapper.selectActiveByIdForUpdate(dictTypeId);
        if (entity == null) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_TYPE_NOT_FOUND);
        }
        return entity;
    }

    private SysDictValueEntity requireActiveValue(int dictTypeId, int dictValueId) {
        SysDictValueEntity entity = dictValueMapper.selectOne(new LambdaQueryWrapper<SysDictValueEntity>()
                .eq(SysDictValueEntity::getId, dictValueId)
                .eq(SysDictValueEntity::getDictTypeId, dictTypeId));
        if (entity == null) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_VALUE_NOT_FOUND);
        }
        return entity;
    }

    private SysDictValueEntity requireActiveValueForUpdate(int dictTypeId, int dictValueId) {
        SysDictValueEntity entity = dictValueMapper.selectActiveByIdForUpdate(dictValueId, dictTypeId);
        if (entity == null) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_VALUE_NOT_FOUND);
        }
        return entity;
    }

    private void ensureTypeCodeAvailable(String dictCode, Integer excludedTypeId) {
        LambdaQueryWrapper<SysDictTypeEntity> queryWrapper = new LambdaQueryWrapper<SysDictTypeEntity>()
                .eq(SysDictTypeEntity::getDictCode, dictCode);
        if (excludedTypeId != null) {
            queryWrapper.ne(SysDictTypeEntity::getId, excludedTypeId);
        }
        if (dictTypeMapper.selectCount(queryWrapper) > 0) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_TYPE_CODE_EXISTS);
        }
    }

    private void ensureValueCodeAvailable(int dictTypeId, String dictValue, Integer excludedValueId) {
        LambdaQueryWrapper<SysDictValueEntity> queryWrapper = new LambdaQueryWrapper<SysDictValueEntity>()
                .eq(SysDictValueEntity::getDictTypeId, dictTypeId)
                .eq(SysDictValueEntity::getDictValue, dictValue);
        if (excludedValueId != null) {
            queryWrapper.ne(SysDictValueEntity::getId, excludedValueId);
        }
        if (dictValueMapper.selectCount(queryWrapper) > 0) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_VALUE_EXISTS);
        }
    }

    private void ensureMutable(String builtInFlag) {
        if (YesNoFlagEnum.YES.code().equals(builtInFlag)) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.BUILT_IN_DICTIONARY_IMMUTABLE);
        }
    }

    private static <T, R> PageResult<R> toPageResult(IPage<T> page, Function<T, R> converter) {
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

    private String normalizeOptionalText(String value) {
        return value == null ? null : value.trim();
    }

}
