package com.aiyi.game.dnfserver.server;

import com.aiyi.game.dnfserver.dao.AccountVODao;
import com.aiyi.game.dnfserver.dao.User;
import com.aiyi.game.dnfserver.entity.AccountVO;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.Map;

/**
 * Super-admin endpoint for inspecting and updating core server configuration.
 */
@RestController
@RequestMapping("/api/v1/admin/server-config")
public class ServerConfigController {
    private final ServerConfigService serverConfigService;
    private final AccountVODao accounts;

    public ServerConfigController(ServerConfigService serverConfigService, AccountVODao accounts) {
        this.serverConfigService = serverConfigService;
        this.accounts = accounts;
    }

    private void requireAdministrator(User user) {
        AccountVO account = user == null ? null : accounts.get(user.getId());
        if (account == null || !account.isSuperAdmin()) {
            throw new ServerConfigPermissionException();
        }
    }

    @GetMapping
    public Map<String, Object> getConfig(@RequestAttribute("LOGIN_USER") User user) throws Exception {
        requireAdministrator(user);
        return serverConfigService.getConfig();
    }

    @PutMapping("/max-level")
    public Map<String, Object> updateMaxLevel(
            @RequestAttribute("LOGIN_USER") User user,
            @RequestBody(required = false) MaxLevelRequest request) throws Exception {
        requireAdministrator(user);
        if (request == null || request.getMaxLevel() == null) {
            throw new IllegalArgumentException("请填写最高等级");
        }
        boolean restart = request.getRestartChannels() == null || request.getRestartChannels();
        return serverConfigService.updateMaxLevel(request.getMaxLevel(), restart);
    }

    @ExceptionHandler(ServerConfigPermissionException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public Map<String, String> denied() {
        return Collections.singletonMap("message", "只有超管可以修改服务器配置");
    }

    public static class MaxLevelRequest {
        private Integer maxLevel;
        private Boolean restartChannels;

        public Integer getMaxLevel() {
            return maxLevel;
        }

        public void setMaxLevel(Integer maxLevel) {
            this.maxLevel = maxLevel;
        }

        public Boolean getRestartChannels() {
            return restartChannels;
        }

        public void setRestartChannels(Boolean restartChannels) {
            this.restartChannels = restartChannels;
        }
    }

    private static class ServerConfigPermissionException extends RuntimeException { }
}
