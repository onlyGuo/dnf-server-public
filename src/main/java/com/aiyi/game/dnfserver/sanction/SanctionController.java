package com.aiyi.game.dnfserver.sanction;

import com.aiyi.game.dnfserver.conf.GmAllowed;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@GmAllowed
@RequestMapping("api/v1/sanctions")
public class SanctionController {
    private final SanctionService sanctions;

    public SanctionController(SanctionService sanctions) {
        this.sanctions = sanctions;
    }

    @GetMapping
    public Map<String, Object> list(@RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) Long mId,
                                    @RequestParam(required = false) String category,
                                    @RequestParam(required = false) Boolean includeHackLogs) {
        return sanctions.list(keyword, mId, category, includeHackLogs);
    }

    @GetMapping("presets")
    public List<SanctionService.PunishTypeOption> presets() {
        return sanctions.getPunishPresets();
    }

    @GetMapping("account-summary")
    public Map<Long, Map<String, Object>> accountSummary(@RequestParam(required = false) List<Long> mIds) {
        return sanctions.accountSummaries(mIds);
    }

    @PostMapping("apply")
    public Map<String, Object> apply(@RequestBody SanctionService.ApplyRequest request) {
        return sanctions.applySanction(request);
    }

    @PostMapping("release")
    public Map<String, Object> release(@RequestBody ReleaseRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("参数不能为空");
        }
        return sanctions.releaseSingle(request.getCategory(), request.getKeys());
    }

    @PostMapping("release-account")
    public Map<String, Object> releaseAccount(@RequestBody ReleaseAccountRequest request) {
        if (request == null || request.getmId() == null || request.getmId() <= 0) {
            throw new IllegalArgumentException("请指定要解除的账号 ID");
        }
        boolean includeLogs = request.getIncludeHackLogs() == null || request.getIncludeHackLogs();
        return sanctions.releaseAccount(request.getmId(), includeLogs);
    }

    @PostMapping("release-all")
    public Map<String, Object> releaseAll(@RequestBody(required = false) ReleaseAllRequest request) {
        boolean includeLogs = request == null || request.getIncludeHackLogs() == null || request.getIncludeHackLogs();
        return sanctions.releaseAll(includeLogs);
    }

    public static class ReleaseRequest {
        private String category;
        private Map<String, Object> keys;

        public String getCategory() { return category; }
        public void setCategory(String category) { this.category = category; }
        public Map<String, Object> getKeys() { return keys; }
        public void setKeys(Map<String, Object> keys) { this.keys = keys; }
    }

    public static class ReleaseAccountRequest {
        private Long mId;
        private Boolean includeHackLogs;

        public Long getmId() { return mId; }
        public void setmId(Long mId) { this.mId = mId; }
        public Boolean getIncludeHackLogs() { return includeHackLogs; }
        public void setIncludeHackLogs(Boolean includeHackLogs) { this.includeHackLogs = includeHackLogs; }
    }

    public static class ReleaseAllRequest {
        private Boolean includeHackLogs;

        public Boolean getIncludeHackLogs() { return includeHackLogs; }
        public void setIncludeHackLogs(Boolean includeHackLogs) { this.includeHackLogs = includeHackLogs; }
    }
}
