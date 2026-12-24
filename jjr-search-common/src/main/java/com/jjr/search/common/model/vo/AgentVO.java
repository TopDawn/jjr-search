package com.jjr.search.common.model.vo;

import lombok.Data;

import java.util.List;

/**
 * 经纪人检索结果项。空值在前端兜底为 0 或 "-"，DTO 已用包装类型允许 null。
 */
@Data
public class AgentVO {
    private String agentId;
    private String name;
    private String phone;
    private String storeName;
    private List<String> areaList;
    private List<String> houseProjectList;
    private Integer lookCount30d;
    private Integer transferCallCount;
    private Integer dealCount;
    private List<String> businessType;
    private Float score;
    private Integer workYears;
    private List<String> tagList;

    /** 命中高亮片段 */
    private List<String> highlightFragments;
}
