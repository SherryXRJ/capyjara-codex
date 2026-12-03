package com.capyjara.authorizationserver.authentication;

import java.util.Locale;

import com.capyjara.common.core.enums.EnableStatusEnum;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.capyjara.authorizationserver.entity.user.SysWebUserEntity;
import com.capyjara.authorizationserver.mapper.user.SysWebUserMapper;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class WebUserDetailsService implements UserDetailsService {

    private static final String ACTIVE_RECORD = "NO";

    private final SysWebUserMapper sysWebUserMapper;

    public WebUserDetailsService(SysWebUserMapper sysWebUserMapper) {
        this.sysWebUserMapper = sysWebUserMapper;
    }

    @Override
    public UserDetails loadUserByUsername(String account) throws UsernameNotFoundException {
        String normalizedAccount = account.trim().toLowerCase(Locale.ROOT);
        SysWebUserEntity user = sysWebUserMapper.selectOne(new LambdaQueryWrapper<SysWebUserEntity>()
                .select(
                        SysWebUserEntity::getId,
                        SysWebUserEntity::getAccount,
                        SysWebUserEntity::getPasswordHash,
                        SysWebUserEntity::getDisplayName,
                        SysWebUserEntity::getEmail,
                        SysWebUserEntity::getUserStatus)
                .eq(SysWebUserEntity::getAccount, normalizedAccount)
                .eq(SysWebUserEntity::getDeleteFlag, ACTIVE_RECORD));

        if (user == null) {
            throw new UsernameNotFoundException(AuthenticationApiErrorCodeEnum.INVALID_CREDENTIALS.message());
        }

        return new WebUserPrincipal(
                user.getId(),
                user.getAccount(),
                user.getPasswordHash(),
                user.getDisplayName(),
                user.getEmail(),
                EnableStatusEnum.ENABLED.code().equals(user.getUserStatus()));
    }
}
