package com.capyjara.authorizationserver.dto.dictionary;

import com.capyjara.common.web.api.page.PageQuery;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class DictionaryRequests {

    private DictionaryRequests() {}

    public static class DictionaryTypeQuery extends PageQuery {

        @Size(max = 64)
        private String dictCode;

        @Size(max = 100)
        private String dictName;

        public String getDictCode() {
            return dictCode;
        }

        public void setDictCode(String dictCode) {
            this.dictCode = dictCode;
        }

        public String getDictName() {
            return dictName;
        }

        public void setDictName(String dictName) {
            this.dictName = dictName;
        }
    }

    public static class DictionaryValueQuery extends PageQuery {

        @Size(max = 64)
        private String dictValue;

        @Size(max = 100)
        private String dictLabel;

        public String getDictValue() {
            return dictValue;
        }

        public void setDictValue(String dictValue) {
            this.dictValue = dictValue;
        }

        public String getDictLabel() {
            return dictLabel;
        }

        public void setDictLabel(String dictLabel) {
            this.dictLabel = dictLabel;
        }
    }

    public record CreateDictionaryTypeRequest(
            @NotBlank @Size(max = 64) String dictCode,
            @NotBlank @Size(max = 100) String dictName,
            @Size(max = 500) String description) {}

    public record UpdateDictionaryTypeRequest(
            @NotBlank @Size(max = 64) String dictCode,
            @NotBlank @Size(max = 100) String dictName,
            @Size(max = 500) String description) {}

    public record CreateDictionaryValueRequest(
            @NotBlank @Size(max = 64) String dictValue,
            @NotBlank @Size(max = 100) String dictLabel,
            @NotNull @PositiveOrZero Integer sortOrder) {}

    public record UpdateDictionaryValueRequest(
            @NotBlank @Size(max = 64) String dictValue,
            @NotBlank @Size(max = 100) String dictLabel,
            @NotNull @PositiveOrZero Integer sortOrder) {}
}
