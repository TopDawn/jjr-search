package com.jjr.search.dump.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jjr.search.common.model.doc.AgentDoc;
import com.jjr.search.dump.converter.AgentDocConverter;
import com.jjr.search.dump.sync.AgentEsWriter;
import org.apache.rocketmq.spring.annotation.ConsumeMode;
import org.apache.rocketmq.spring.annotation.MessageModel;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Canal 增量消费者。
 *
 * 幂等：ES _id = agent_id，重复消费即覆盖；
 * 顺序：Canal 侧按 agent_id 做 MQ 分区键，同经纪人变更落到同一队列串行消费，避免乱序。
 * 防旧覆盖新：AgentEsWriter 写入带 external version = update_time。
 * 失败重试：抛异常由 RocketMQ 重试，达到上限进死信队列（DLQ）由独立补偿消费者处理。
 */
@Component
@ConditionalOnProperty(name = "dump.canal.enabled", havingValue = "true")
@RocketMQMessageListener(
        topic = "${dump.canal.topic:canal_agent_topic}",
        consumerGroup = "${dump.canal.group:jjr_search_dump_group}",
        consumeMode = ConsumeMode.CONCURRENTLY,
        messageModel = MessageModel.CLUSTERING
)
public class AgentCanalConsumer implements RocketMQListener<String> {

    private static final Logger log = LoggerFactory.getLogger(AgentCanalConsumer.class);

    @Autowired
    private AgentDocConverter converter;
    @Autowired
    private AgentEsWriter esWriter;

    @Value("${dump.canal.agent-table:agent}")
    private String agentTable;

    private final ObjectMapper mapper = new ObjectMapper();

    @Override
    public void onMessage(String message) {
        try {
            CanalFlatMessage msg = mapper.readValue(message, CanalFlatMessage.class);
            if (msg == null || msg.getData() == null || msg.getData().isEmpty()) {
                return;
            }
            // 只处理经纪人主表；关联表变更需单独 topic 或在此回查主表整体覆盖（见文档 2.1）
            if (!agentTable.equalsIgnoreCase(msg.getTable())) {
                return;
            }

            List<AgentDoc> docs = new ArrayList<>(msg.getData().size());
            for (Map<String, Object> row : msg.getData()) {
                // DELETE：ES 端按 _id 删除（如需保留历史可改为标记）
                if ("DELETE".equalsIgnoreCase(msg.getType())) {
                    Object id = row.get("agent_id");
                    if (id != null) {
                        // 交由 AgentEsWriter 扩展或单独 DeleteRequest 处理，此处仅记录
                        log.info("收到 DELETE agent_id={}，需在 DeleteWriter 处理", id);
                    }
                    continue;
                }
                AgentDoc doc = converter.convert(row);
                if (doc != null && doc.getAgentId() != null) {
                    docs.add(doc);
                }
            }
            esWriter.bulkUpsert(docs);
        } catch (Exception e) {
            // 抛出触发 MQ 重试
            log.error("Canal 消息处理失败，将重试: {}", message, e);
            throw new RuntimeException(e);
        }
    }
}
