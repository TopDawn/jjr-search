package com.jjr.search.dump.consumer;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * Canal 投递到 RocketMQ 的 FlatMessage 简化结构（Canal 1.1.x）。
 * 字段名与 Canal 官方 FlatMessage 对齐，未用到的字段省略。
 */
@Data
public class CanalFlatMessage {

    @JsonProperty("database")
    private String database;

    @JsonProperty("table")
    private String table;

    /** INSERT / UPDATE / DELETE */
    @JsonProperty("type")
    private String type;

    /** 变更行，每行是 字段名->值 */
    @JsonProperty("data")
    private List<Map<String, Object>> data;

    @JsonProperty("es")
    private Long es;
}
