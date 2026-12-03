package com.capyjara.authorizationserver.service.dictionary;

import java.util.List;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.alicp.jetcache.anno.Cached;
import com.alicp.jetcache.anno.CacheType;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryResponses.DictionaryOptionResponse;
import com.capyjara.authorizationserver.entity.dictionary.SysDictTypeEntity;
import com.capyjara.authorizationserver.entity.dictionary.SysDictValueEntity;
import com.capyjara.authorizationserver.exception.dictionary.DictionaryApiErrorCodeEnum;
import com.capyjara.authorizationserver.exception.dictionary.DictionaryApiException;
import com.capyjara.authorizationserver.mapper.dictionary.SysDictTypeMapper;
import com.capyjara.authorizationserver.mapper.dictionary.SysDictValueMapper;
import org.springframework.stereotype.Service;

@Service
public class DictionaryCacheService {

    public static final String CACHE_NAME = "capyjara:authorization-server:dictionary:v2:";

    private final SysDictTypeMapper typeMapper;
    private final SysDictValueMapper valueMapper;

    public DictionaryCacheService(SysDictTypeMapper typeMapper, SysDictValueMapper valueMapper) {
        this.typeMapper = typeMapper;
        this.valueMapper = valueMapper;
    }

    @Cached(name = CACHE_NAME, key = "args[0]", cacheType = CacheType.REMOTE, cacheNullValue = false)
    public List<DictionaryOptionResponse> getOptions(String dictCode) {
        var type = typeMapper.selectOne(new LambdaQueryWrapper<SysDictTypeEntity>()
                .eq(SysDictTypeEntity::getDictCode, dictCode));
        if (type == null) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_TYPE_NOT_FOUND);
        }
        return valueMapper.selectList(new LambdaQueryWrapper<SysDictValueEntity>()
                        .eq(SysDictValueEntity::getDictTypeId, type.getId())
                        .orderByAsc(SysDictValueEntity::getSortOrder)
                        .orderByAsc(SysDictValueEntity::getId))
                .stream()
                .map(v -> new DictionaryOptionResponse(
                        v.getDictValue(), v.getDictLabel(), v.getSortOrder()))
                .toList();
    }
}
