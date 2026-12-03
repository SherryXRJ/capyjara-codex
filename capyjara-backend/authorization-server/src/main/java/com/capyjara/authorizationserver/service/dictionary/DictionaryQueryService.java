package com.capyjara.authorizationserver.service.dictionary;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.capyjara.authorizationserver.dto.dictionary.DictionaryResponses.DictionaryOptionResponse;
import org.springframework.stereotype.Service;

@Service
public class DictionaryQueryService {

    private final DictionaryCacheService cacheService;

    public DictionaryQueryService(DictionaryCacheService cacheService) {
        this.cacheService = cacheService;
    }

    public Map<String, List<DictionaryOptionResponse>> getOptions(List<String> codes) {
        Map<String, List<DictionaryOptionResponse>> options = new LinkedHashMap<>();
        for (String code : codes.stream().distinct().toList()) {
            options.put(code, cacheService.getOptions(code));
        }
        return options;
    }
}
