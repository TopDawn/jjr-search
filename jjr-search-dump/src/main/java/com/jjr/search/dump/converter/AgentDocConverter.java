package com.jjr.search.dump.converter;

import com.jjr.search.common.enums.BusinessType;
import com.jjr.search.common.model.doc.AgentDoc;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * MySQL 行（Map 形式）→ AgentDoc 转换。
 * 关联表字段（area_list/house_project_list/tag_list/business_type）若在 MySQL 中
 * 以逗号分隔字符串存储，这里拆成数组；若来自关联表，请在 service 层 join 回填后传入完整 Map。
 */
@Component
public class AgentDocConverter {

    private static final String COMMA = ",";

    @SuppressWarnings("unchecked")
    public AgentDoc convert(Map<String, Object> row) {
        if (row == null) {
            return null;
        }
        AgentDoc doc = new AgentDoc();
        doc.setAgentId(asString(row.get("agent_id")));
        doc.setName(asString(row.get("name")));
        doc.setPhone(asString(row.get("phone")));
        doc.setStoreName(asString(row.get("store_name")));
        doc.setAreaList(split(asString(row.get("area_list"))));
        doc.setHouseProjectList(split(asString(row.get("house_project_list"))));
        doc.setLookCount30d(asInt(row.get("look_count_30d")));
        doc.setTransferCallCount(asInt(row.get("transfer_call_count")));
        doc.setDealCount(asInt(row.get("deal_count")));
        doc.setBusinessType(parseBusinessTypes(asString(row.get("business_type"))));
        doc.setScore(asFloat(row.get("score")));
        doc.setWorkYears(asInt(row.get("work_years")));
        doc.setTagList(split(asString(row.get("tag_list"))));
        doc.setUpdateTime(asLong(row.get("update_time")));
        return doc;
    }

    /** Canal binlog 行里的字段已是数组/多值时，复用此方法扩展解析（此处保留扩展点） */
    public List<BusinessType> parseBusinessTypes(String raw) {
        List<BusinessType> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) {
            return out;
        }
        for (String s : raw.split(COMMA)) {
            String t = s.trim();
            if (t.isEmpty()) continue;
            try { out.add(BusinessType.valueOf(t)); }
            catch (IllegalArgumentException e) { /* 忽略未知枚举，记录可在此扩展 */ }
        }
        return out;
    }

    private List<String> split(String s) {
        if (s == null || s.isEmpty()) return new ArrayList<>();
        return new ArrayList<>(Arrays.asList(s.split(COMMA)));
    }

    private String asString(Object o) { return o == null ? null : o.toString(); }

    private Integer asInt(Object o) {
        if (o == null) return null;
        if (o instanceof Number) return ((Number) o).intValue();
        try { return Integer.parseInt(o.toString()); } catch (NumberFormatException e) { return null; }
    }

    private Float asFloat(Object o) {
        if (o == null) return null;
        if (o instanceof Number) return ((Number) o).floatValue();
        try { return Float.parseFloat(o.toString()); } catch (NumberFormatException e) { return null; }
    }

    private Long asLong(Object o) {
        if (o == null) return null;
        if (o instanceof Number) return ((Number) o).longValue();
        try { return Long.parseLong(o.toString()); } catch (NumberFormatException e) { return null; }
    }
}
