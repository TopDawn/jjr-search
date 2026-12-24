package com.jjr.search.dump.controller;

import com.jjr.search.dump.service.AgentFullSyncService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * 全量同步触发接口（仅运维使用，生产环境建议加鉴权/内网限制）。
 * 调用：POST /dump/full-sync?physicalIndex=agent_index_v1
 */
@RestController
@RequestMapping("/dump")
public class FullSyncController {

    @Autowired
    private AgentFullSyncService fullSyncService;

    @Value("${dump.full-sync.mapping-resource:es-mapping.json}")
    private String mappingResource;

    @PostMapping("/full-sync")
    public String fullSync(@RequestParam String physicalIndex) throws Exception {
        String mapping = StreamUtils.copyToString(
                new ClassPathResource(mappingResource).getInputStream(), StandardCharsets.UTF_8);
        fullSyncService.fullSync(physicalIndex, mapping);
        return "ok";
    }
}
