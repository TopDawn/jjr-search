package com.jjr.search.common.model.doc;

import com.jjr.search.common.enums.BusinessType;
import com.jjr.search.common.es.AgentIndexConstants;
import lombok.Data;

import java.util.List;

/**
 * ES 文档模型，对应 {@link AgentIndexConstants#ALIAS} 的 _doc。
 * 注意：ES 7.x 已无 mapping type，此处仅作 Java 侧结构映射，不参与 ES mapping 声明。
 */
@Data
public class AgentDoc {

    /** 主键，作为 ES _id，保证 upsert 幂等 */
    private String agentId;
    private String name;
    private String phone;
    private String storeName;

    /** 负责板块（数组） */
    private List<String> areaList;
    /** 主营楼盘（数组） */
    private List<String> houseProjectList;

    private Integer lookCount30d;
    private Integer transferCallCount;
    private Integer dealCount;

    /** 业务类型多值 */
    private List<BusinessType> businessType;

    /** 服务评分，ES 为 scaled_float */
    private Float score;
    private Integer workYears;

    /** 标签（数组） */
    private List<String> tagList;

    /** 更新时间（毫秒），兼作 ES external version 防旧覆盖新 */
    private Long updateTime;
}
