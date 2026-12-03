package com.capyjara.authorizationserver.service.dictionary;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.capyjara.authorizationserver.entity.dictionary.SysDictTypeEntity;
import com.capyjara.authorizationserver.mapper.dictionary.SysDictTypeMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "authorization-server.dictionary", name = "warmup-enabled",
        havingValue = "true", matchIfMissing = true)
public class DictionaryCacheWarmup implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(DictionaryCacheWarmup.class);
    private final SysDictTypeMapper typeMapper;
    private final DictionaryCacheService cacheService;

    public DictionaryCacheWarmup(SysDictTypeMapper typeMapper, DictionaryCacheService cacheService) {
        this.typeMapper = typeMapper;
        this.cacheService = cacheService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            for (var type : typeMapper.selectList(new LambdaQueryWrapper<SysDictTypeEntity>())) {
                cacheService.getOptions(type.getDictCode());
            }
        } catch (RuntimeException exception) {
            logger.warn("Dictionary cache warmup incomplete; normal reads will retry loading ({})",
                    exception.getClass().getSimpleName());
        }
    }
}
