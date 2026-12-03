package com.capyjara.authorizationserver.dto.dictionary;

import com.capyjara.common.cache.CacheJsonValue;
import com.capyjara.authorizationserver.entity.dictionary.SysDictTypeEntity;
import com.capyjara.authorizationserver.entity.dictionary.SysDictValueEntity;

public final class DictionaryResponses {

    private DictionaryResponses() {}

    public record DictionaryOptionResponse(String value, String label, int sortOrder) implements CacheJsonValue {}

    public record DictionaryTypeResponse(
            int id, String dictCode, String dictName, String description, String builtInFlag) {

        public static DictionaryTypeResponse from(SysDictTypeEntity entity) {
            return new DictionaryTypeResponse(
                    entity.getId(),
                    entity.getDictCode(),
                    entity.getDictName(),
                    entity.getDescription(),
                    entity.getBuiltInFlag());
        }
    }

    public record DictionaryValueResponse(
            int id,
            int dictTypeId,
            String dictValue,
            String dictLabel,
            int sortOrder,
            String builtInFlag) {

        public static DictionaryValueResponse from(SysDictValueEntity entity) {
            return new DictionaryValueResponse(
                    entity.getId(),
                    entity.getDictTypeId(),
                    entity.getDictValue(),
                    entity.getDictLabel(),
                    entity.getSortOrder(),
                    entity.getBuiltInFlag());
        }
    }
}
