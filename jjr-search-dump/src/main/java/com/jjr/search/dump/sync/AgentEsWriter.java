package com.jjr.search.dump.sync;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jjr.search.common.es.AgentIndexConstants;
import com.jjr.search.common.model.doc.AgentDoc;
import org.elasticsearch.action.bulk.BulkRequest;
import org.elasticsearch.action.bulk.BulkResponse;
import org.elasticsearch.action.index.IndexRequest;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.common.xcontent.XContentType;
import org.elasticsearch.index.VersionType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * ES 批量写入。以 agent_id 作为 _id 实现幂等覆盖（upsert 语义），
 * 同时带 external version = update_time(ms)，ES 会拒绝版本号更旧的写入，防乱序"旧覆盖新"。
 */
@Service
public class AgentEsWriter {

    private static final Logger log = LoggerFactory.getLogger(AgentEsWriter.class);

    @Autowired
    private RestHighLevelClient client;

    private final ObjectMapper mapper = new ObjectMapper();

    /** 增量路径：写别名（保持原语义，AgentCanalConsumer 不变） */
    public void bulkUpsert(List<AgentDoc> docs) {
        bulkUpsert(docs, AgentIndexConstants.ALIAS);
    }

    /**
     * 全量路径：写显式目标索引（physicalIndex），切别名后检索才走别名。
     * _id / version 逻辑与增量共享，确保幂等与防乱序行为一致。
     */
    public void bulkUpsert(List<AgentDoc> docs, String index) {
        if (docs == null || docs.isEmpty()) {
            return;
        }
        BulkRequest bulk = new BulkRequest();
        for (AgentDoc doc : docs) {
            try {
                String id = doc.getAgentId();
                if (id == null || id.isEmpty()) {
                    log.warn("跳过缺少 agent_id 的文档: {}", doc);
                    continue;
                }
                String json = mapper.writeValueAsString(doc);
                IndexRequest req = new IndexRequest(index)
                        .id(id)
                        .source(json, XContentType.JSON);

                // 防旧覆盖：external version + update_time 单调递增
                if (doc.getUpdateTime() != null && doc.getUpdateTime() > 0) {
                    req.versionType(VersionType.EXTERNAL);
                    req.version(doc.getUpdateTime());
                }
                bulk.add(req);
            } catch (Exception e) {
                log.error("组装 IndexRequest 失败 agentId={}", doc.getAgentId(), e);
            }
        }
        if (bulk.numberOfActions() == 0) {
            return;
        }
        try {
            BulkResponse resp = client.bulk(bulk, RequestOptions.DEFAULT);
            if (resp.hasFailures()) {
                // 部分失败：记录并告警，失败的条目可进死信补偿
                log.error("ES bulk 部分失败: {}", resp.buildFailureMessage());
            }
        } catch (Exception e) {
            // 整批失败：抛出由 MQ 消费重试机制处理（重试 N 次后进 DLQ）
            throw new RuntimeException("ES bulk 写入失败", e);
        }
    }
}
