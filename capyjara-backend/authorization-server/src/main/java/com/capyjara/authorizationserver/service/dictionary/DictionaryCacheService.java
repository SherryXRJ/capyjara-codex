package com.capyjara.authorizationserver.service.dictionary;

import java.util.List;

import com.alicp.jetcache.anno.Cached;
import com.alicp.jetcache.anno.CacheType;
import com.capyjara.authorizationserver.dto.dictionary.DictionaryResponses.DictionaryOptionResponse;
import com.capyjara.authorizationserver.exception.dictionary.DictionaryApiErrorCodeEnum;
import com.capyjara.authorizationserver.exception.dictionary.DictionaryApiException;
import com.capyjara.authorizationserver.repository.dictionary.DictionaryRepository;
import org.springframework.stereotype.Service;

@Service
public class DictionaryCacheService {

    public static final String CACHE_NAME = "capyjara:authorization-server:dictionary:v2:";

    private final DictionaryRepository dictionaryRepository;

    public DictionaryCacheService(DictionaryRepository dictionaryRepository) {
        this.dictionaryRepository = dictionaryRepository;
    }

    @Cached(name = CACHE_NAME, key = "args[0]", cacheType = CacheType.REMOTE, cacheNullValue = false)
    public List<DictionaryOptionResponse> getOptions(String dictCode) {
        var type = dictionaryRepository.findTypeByCode(dictCode);
        if (type == null) {
            throw new DictionaryApiException(DictionaryApiErrorCodeEnum.DICTIONARY_TYPE_NOT_FOUND);
        }
        return dictionaryRepository.findValuesByTypeId(type.getId())
                .stream()
                .map(v -> new DictionaryOptionResponse(
                        v.getDictValue(), v.getDictLabel(), v.getSortOrder()))
                .toList();
    }
}
