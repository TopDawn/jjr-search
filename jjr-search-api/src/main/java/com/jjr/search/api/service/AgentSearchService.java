package com.jjr.search.api.service;

import com.jjr.search.common.enums.BusinessType;
import com.jjr.search.common.model.dto.AgentSearchRequest;
import com.jjr.search.common.model.vo.AgentSearchResponse;
import com.jjr.search.common.model.vo.AgentVO;

import java.util.List;
import java.util.Map;

/**
 * 经纪人检索服务。
 */
public interface AgentSearchService {

    /** 组合检索 + 分页 + 排序 + 高亮 */
    AgentSearchResponse search(AgentSearchRequest request);

    /** 按 agent_id 查详情（ES 查不到可降级回查 MySQL，见文档 6） */
    AgentVO getById(String agentId);

    /** 按区域聚合经纪人数量（筛选面板用，聚合必须用 area_list.keyword） */
    Map<String, Long> aggregateByArea(List<BusinessType> businessTypes);
}
