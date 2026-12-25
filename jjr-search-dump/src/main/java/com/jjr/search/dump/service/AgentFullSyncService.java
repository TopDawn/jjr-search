package com.jjr.search.dump.service;

import com.jjr.search.common.es.AgentIndexConstants;
import com.jjr.search.common.model.doc.AgentDoc;
import com.jjr.search.dump.converter.AgentDocConverter;
import com.jjr.search.dump.sync.AgentEsWriter;
import org.elasticsearch.action.admin.indices.alias.IndicesAliasesRequest;
import org.elasticsearch.action.admin.indices.alias.get.GetAliasesRequest;
import org.elasticsearch.client.GetAliasesResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.client.indices.CreateIndexRequest;
import org.elasticsearch.client.indices.GetIndexRequest;
import org.elasticsearch.cluster.metadata.AliasMetaData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 全量初始化：MySQL → ES。
 *
 * 流程：
 * 1. 创建带版本后缀的新物理索引 agent_index_vN（便于灰度/回滚）
 * 2. 按 agent_id 有序游标分页（WHERE agent_id > #{lastId}），避免深分页
 * 3. 组装 AgentDoc，批量 bulk 写入新索引
 * 4. alias 切换：移除旧索引对 agent_index 的别名，新索引加上
 * 5. 保留旧索引一段时间再删除（回滚用）
 * 6. 增量补偿：全量期间增量照常进 MQ，全量完成后按 update_time > 全量开始时间 再扫一遍
 *
 * 注意：全量任务用独立接口/定时触发，不与 Canal 增量混用。
 */
@Service
public class AgentFullSyncService {

    private static final Logger log = LoggerFactory.getLogger(AgentFullSyncService.class);

    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private AgentEsWriter esWriter;
    @Autowired
    private AgentDocConverter converter;
    @Autowired
    private RestHighLevelClient client;

    @Value("${dump.full-sync.page-size:5000}")
    private int pageSize;

    @Value("${dump.full-sync.batch-size:1000}")
    private int batchSize;

    @Value("${dump.full-sync.sleep-ms:50}")
    private long sleepMs;

    /**
     * 执行全量同步。physicalIndex 为新物理索引名（如 agent_index_v1）。
     * mappingBody 为索引 settings/mappings JSON，由调用方传入（见 docs/es-mapping.json）。
     */
    public void fullSync(String physicalIndex, String mappingBody) throws Exception {
        long startMs = System.currentTimeMillis();
        log.info("全量同步开始, 目标索引={}, startMs={}", physicalIndex, startMs);

        // 1. 建索引（若不存在）
        GetIndexRequest exists = new GetIndexRequest(physicalIndex);
        if (!client.indices().exists(exists, RequestOptions.DEFAULT)) {
            CreateIndexRequest create = new CreateIndexRequest(physicalIndex);
            create.source(mappingBody, org.elasticsearch.common.xcontent.XContentType.JSON);
            client.indices().create(create, RequestOptions.DEFAULT);
            log.info("已创建索引 {}", physicalIndex);
        }

        // 2. 游标分页，按 agent_id 有序
        long lastId = 0L;
        int total = 0;
        List<AgentDoc> buffer = new ArrayList<>(batchSize);
        while (true) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT * FROM agent WHERE agent_id > ? ORDER BY agent_id LIMIT ?",
                    lastId, pageSize);
            if (rows.isEmpty()) break;
            for (Map<String, Object> row : rows) {
                AgentDoc doc = converter.convert(row);
                if (doc != null && doc.getAgentId() != null) {
                    buffer.add(doc);
                    if (buffer.size() >= batchSize) {
                        esWriter.bulkUpsert(buffer, physicalIndex);
                        total += buffer.size();
                        buffer.clear();
                        Thread.sleep(sleepMs); // 限速，避免压垮 ES
                    }
                }
                Object id = row.get("agent_id");
                if (id instanceof Number) lastId = ((Number) id).longValue();
            }
            if (rows.size() < pageSize) break;
        }
        if (!buffer.isEmpty()) {
            esWriter.bulkUpsert(buffer, physicalIndex);
            total += buffer.size();
        }
        log.info("全量写入完成, 共 {} 条", total);

        // 3. 增量补偿：扫全量期间 update_time > startMs 的记录再覆盖一次
        compensate(startMs, physicalIndex);

        // 4. alias 切换
        switchAlias(physicalIndex);
        log.info("全量同步结束, alias 已切换到 {}", physicalIndex);
    }

    /** 全量期间漏写的增量补偿（写入本次新物理索引，避免切别名后丢失） */
    private void compensate(long sinceMs, String physicalIndex) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM agent WHERE update_time >= FROM_UNIXTIME(? / 1000)", sinceMs);
        if (rows.isEmpty()) return;
        List<AgentDoc> docs = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            AgentDoc doc = converter.convert(row);
            if (doc != null && doc.getAgentId() != null) docs.add(doc);
        }
        esWriter.bulkUpsert(docs, physicalIndex);
        log.info("增量补偿 {} 条", docs.size());
    }

    /** 原子切换 alias：移除旧索引、挂上新索引 */
    private void switchAlias(String newIndex) throws Exception {
        IndicesAliasesRequest req = new IndicesAliasesRequest();

        // 找出当前挂在 alias 上的旧索引
        GetAliasesRequest getOld = new GetAliasesRequest(AgentIndexConstants.ALIAS);
        GetAliasesResponse resp = client.indices().getAlias(getOld, RequestOptions.DEFAULT);
        for (Map.Entry<String, Set<AliasMetaData>> e : resp.getAliases().entrySet()) {
            String oldIndex = e.getKey();
            if (!oldIndex.equals(newIndex)) {
                req.addAliasAction(new IndicesAliasesRequest.AliasActions(IndicesAliasesRequest.AliasActions.Type.REMOVE)
                        .index(oldIndex).alias(AgentIndexConstants.ALIAS));
                log.info("将移除旧索引 {} 的 alias", oldIndex);
            }
        }
        req.addAliasAction(new IndicesAliasesRequest.AliasActions(IndicesAliasesRequest.AliasActions.Type.ADD)
                .index(newIndex).alias(AgentIndexConstants.ALIAS));
        client.indices().updateAliases(req, RequestOptions.DEFAULT);
    }
}
