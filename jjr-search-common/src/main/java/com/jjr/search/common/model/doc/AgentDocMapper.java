package com.jjr.search.common.model.doc;

import com.jjr.search.common.model.vo.AgentVO;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * ES _source Map ↔ AgentVO/AgentDoc 的映射工具，集中处理空值与类型转换。
 */
public final class AgentDocMapper {

    private AgentDocMapper() {}

    public static AgentVO toVO(Map<String, Object> src) {
        AgentVO vo = new AgentVO();
        vo.setAgentId(asString(src.get("agent_id")));
        vo.setName(asString(src.get("name")));
        vo.setPhone(asString(src.get("phone")));
        vo.setStoreName(asString(src.get("store_name")));
        vo.setAreaList(asStringList(src.get("area_list")));
        vo.setHouseProjectList(asStringList(src.get("house_project_list")));
        vo.setLookCount30d(asInt(src.get("look_count_30d")));
        vo.setTransferCallCount(asInt(src.get("transfer_call_count")));
        vo.setDealCount(asInt(src.get("deal_count")));
        vo.setBusinessType(asStringList(src.get("business_type")));
        vo.setScore(asFloat(src.get("score")));
        vo.setWorkYears(asInt(src.get("work_years")));
        vo.setTagList(asStringList(src.get("tag_list")));
        return vo;
    }

    private static String asString(Object o) {
        return o == null ? null : o.toString();
    }

    private static Integer asInt(Object o) {
        if (o == null) return null;
        if (o instanceof Number) return ((Number) o).intValue();
        try { return Integer.parseInt(o.toString()); } catch (NumberFormatException e) { return null; }
    }

    private static Float asFloat(Object o) {
        if (o == null) return null;
        if (o instanceof Number) return ((Number) o).floatValue();
        try { return Float.parseFloat(o.toString()); } catch (NumberFormatException e) { return null; }
    }

    @SuppressWarnings("unchecked")
    private static List<String> asStringList(Object o) {
        if (o == null) return null;
        if (o instanceof List) {
            List<String> out = new ArrayList<>(((List<Object>) o).size());
            for (Object item : (List<Object>) o) out.add(item == null ? null : item.toString());
            return out;
        }
        List<String> out = new ArrayList<>(1);
        out.add(o.toString());
        return out;
    }
}
