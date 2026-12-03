package com.capyjara.authorizationserver.repository.dictionary;

import java.time.LocalDateTime;
import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.capyjara.authorizationserver.entity.dictionary.SysDictTypeEntity;
import com.capyjara.authorizationserver.entity.dictionary.SysDictValueEntity;
import com.capyjara.authorizationserver.mapper.dictionary.SysDictTypeMapper;
import com.capyjara.authorizationserver.mapper.dictionary.SysDictValueMapper;
import org.springframework.stereotype.Repository;

/** Aggregates dictionary type and value persistence for dictionary use cases. */
@Repository
public class DictionaryRepository {

    private final SysDictTypeMapper typeMapper;
    private final SysDictValueMapper valueMapper;

    public DictionaryRepository(
            SysDictTypeMapper typeMapper,
            SysDictValueMapper valueMapper) {
        this.typeMapper = typeMapper;
        this.valueMapper = valueMapper;
    }

    public Page<SysDictTypeEntity> findTypes(long page, int size, String dictCode, String dictName) {
        LambdaQueryWrapper<SysDictTypeEntity> query = new LambdaQueryWrapper<>();
        query.like(dictCode != null, SysDictTypeEntity::getDictCode, dictCode)
                .like(dictName != null, SysDictTypeEntity::getDictName, dictName)
                .orderByAsc(SysDictTypeEntity::getDictCode);
        return typeMapper.selectPage(new Page<>(page, size), query);
    }

    public SysDictTypeEntity findTypeById(int dictTypeId) {
        return typeMapper.selectById(dictTypeId);
    }

    public SysDictTypeEntity findTypeForUpdate(int dictTypeId) {
        return typeMapper.selectActiveByIdForUpdate(dictTypeId);
    }

    public SysDictTypeEntity findTypeByCode(String dictCode) {
        return typeMapper.selectOne(new LambdaQueryWrapper<SysDictTypeEntity>()
                .eq(SysDictTypeEntity::getDictCode, dictCode));
    }

    public List<SysDictTypeEntity> findAllTypes() {
        return typeMapper.selectList(new LambdaQueryWrapper<SysDictTypeEntity>()
                .orderByAsc(SysDictTypeEntity::getDictCode));
    }

    public List<SysDictValueEntity> findValuesByTypeId(int dictTypeId) {
        return valueMapper.selectList(new LambdaQueryWrapper<SysDictValueEntity>()
                .eq(SysDictValueEntity::getDictTypeId, dictTypeId)
                .orderByAsc(SysDictValueEntity::getSortOrder)
                .orderByAsc(SysDictValueEntity::getId));
    }

    public long countTypesByCode(String dictCode, Integer excludedTypeId) {
        LambdaQueryWrapper<SysDictTypeEntity> query = new LambdaQueryWrapper<SysDictTypeEntity>()
                .eq(SysDictTypeEntity::getDictCode, dictCode);
        if (excludedTypeId != null) {
            query.ne(SysDictTypeEntity::getId, excludedTypeId);
        }
        return typeMapper.selectCount(query);
    }

    public int insertType(SysDictTypeEntity entity) {
        return typeMapper.insert(entity);
    }

    public int updateType(
            int dictTypeId, String dictCode, String dictName, String description, int actorId) {
        return typeMapper.update(null, new LambdaUpdateWrapper<SysDictTypeEntity>()
                .eq(SysDictTypeEntity::getId, dictTypeId)
                .set(SysDictTypeEntity::getDictCode, dictCode)
                .set(SysDictTypeEntity::getDictName, dictName)
                .set(SysDictTypeEntity::getDescription, description)
                .set(SysDictTypeEntity::getUpdateBy, actorId)
                .set(SysDictTypeEntity::getUpdateAt, LocalDateTime.now()));
    }

    public long countValuesForType(int dictTypeId) {
        return valueMapper.selectCount(new LambdaQueryWrapper<SysDictValueEntity>()
                .eq(SysDictValueEntity::getDictTypeId, dictTypeId));
    }

    public Page<SysDictValueEntity> findValues(
            int dictTypeId, long page, int size, String dictValue, String dictLabel) {
        LambdaQueryWrapper<SysDictValueEntity> query = new LambdaQueryWrapper<SysDictValueEntity>()
                .eq(SysDictValueEntity::getDictTypeId, dictTypeId)
                .like(dictValue != null, SysDictValueEntity::getDictValue, dictValue)
                .like(dictLabel != null, SysDictValueEntity::getDictLabel, dictLabel)
                .orderByAsc(SysDictValueEntity::getSortOrder)
                .orderByAsc(SysDictValueEntity::getId);
        return valueMapper.selectPage(new Page<>(page, size), query);
    }

    public SysDictValueEntity findValue(int dictTypeId, int dictValueId) {
        return valueMapper.selectOne(new LambdaQueryWrapper<SysDictValueEntity>()
                .eq(SysDictValueEntity::getId, dictValueId)
                .eq(SysDictValueEntity::getDictTypeId, dictTypeId));
    }

    public SysDictValueEntity findValueForUpdate(int dictTypeId, int dictValueId) {
        return valueMapper.selectActiveByIdForUpdate(dictValueId, dictTypeId);
    }

    public long countValuesByCode(int dictTypeId, String dictValue, Integer excludedValueId) {
        LambdaQueryWrapper<SysDictValueEntity> query = new LambdaQueryWrapper<SysDictValueEntity>()
                .eq(SysDictValueEntity::getDictTypeId, dictTypeId)
                .eq(SysDictValueEntity::getDictValue, dictValue);
        if (excludedValueId != null) {
            query.ne(SysDictValueEntity::getId, excludedValueId);
        }
        return valueMapper.selectCount(query);
    }

    public int insertValue(SysDictValueEntity entity) {
        return valueMapper.insert(entity);
    }

    public int updateValue(
            int dictTypeId,
            int dictValueId,
            String dictValue,
            String dictLabel,
            int sortOrder,
            int actorId) {
        return valueMapper.update(null, new LambdaUpdateWrapper<SysDictValueEntity>()
                .eq(SysDictValueEntity::getId, dictValueId)
                .eq(SysDictValueEntity::getDictTypeId, dictTypeId)
                .set(SysDictValueEntity::getDictValue, dictValue)
                .set(SysDictValueEntity::getDictLabel, dictLabel)
                .set(SysDictValueEntity::getSortOrder, sortOrder)
                .set(SysDictValueEntity::getUpdateBy, actorId)
                .set(SysDictValueEntity::getUpdateAt, LocalDateTime.now()));
    }

    public int softDeleteType(int dictTypeId, int actorId) {
        return typeMapper.softDeleteById(dictTypeId, actorId);
    }

    public int softDeleteValue(int dictTypeId, int dictValueId, int actorId) {
        return valueMapper.softDeleteById(dictValueId, dictTypeId, actorId);
    }
}
