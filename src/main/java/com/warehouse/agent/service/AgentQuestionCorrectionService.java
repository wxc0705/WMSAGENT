package com.warehouse.agent.service;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Agent 问题纠错服务。
 * 只做轻量、可控的业务词纠错，不改变商品名、仓库名、库位名、单号和数量。
 */
@Service
public class AgentQuestionCorrectionService {

    private static final Map<String, String> BUSINESS_TERM_FIXES = new LinkedHashMap<>();

    static {
        BUSINESS_TERM_FIXES.put("挑拨", "调拨");
        BUSINESS_TERM_FIXES.put("条拨", "调拨");
        BUSINESS_TERM_FIXES.put("调拔", "调拨");
        BUSINESS_TERM_FIXES.put("调波", "调拨");
        BUSINESS_TERM_FIXES.put("库存调拔", "库存调拨");
        BUSINESS_TERM_FIXES.put("库存挑拨", "库存调拨");

        BUSINESS_TERM_FIXES.put("采够", "采购");
        BUSINESS_TERM_FIXES.put("彩购", "采购");
        BUSINESS_TERM_FIXES.put("采购但", "采购单");
        BUSINESS_TERM_FIXES.put("采购旦", "采购单");

        BUSINESS_TERM_FIXES.put("销兽", "销售");
        BUSINESS_TERM_FIXES.put("销售但", "销售单");
        BUSINESS_TERM_FIXES.put("销售旦", "销售单");
        BUSINESS_TERM_FIXES.put("销售信", "销售");

        BUSINESS_TERM_FIXES.put("入哭", "入库");
        BUSINESS_TERM_FIXES.put("入裤", "入库");
        BUSINESS_TERM_FIXES.put("如库", "入库");
        BUSINESS_TERM_FIXES.put("出哭", "出库");
        BUSINESS_TERM_FIXES.put("出裤", "出库");

        BUSINESS_TERM_FIXES.put("裤存", "库存");
        BUSINESS_TERM_FIXES.put("库纯", "库存");
        BUSINESS_TERM_FIXES.put("股存", "库存");
        BUSINESS_TERM_FIXES.put("存货量", "库存");

        BUSINESS_TERM_FIXES.put("库为", "库位");
        BUSINESS_TERM_FIXES.put("库卫", "库位");
        BUSINESS_TERM_FIXES.put("仓哭", "仓库");
        BUSINESS_TERM_FIXES.put("仓裤", "仓库");

        BUSINESS_TERM_FIXES.put("补或", "补货");
        BUSINESS_TERM_FIXES.put("不货", "补货");
        BUSINESS_TERM_FIXES.put("安权库存", "安全库存");
        BUSINESS_TERM_FIXES.put("锁订库存", "锁定库存");
        BUSINESS_TERM_FIXES.put("所定库存", "锁定库存");
        BUSINESS_TERM_FIXES.put("可用裤存", "可用库存");

        BUSINESS_TERM_FIXES.put("滞消", "滞销");
        BUSINESS_TERM_FIXES.put("制销", "滞销");
        BUSINESS_TERM_FIXES.put("热消", "热销");
        BUSINESS_TERM_FIXES.put("畅消", "畅销");
    }

    public CorrectionResult correct(String question) {
        if (question == null || question.isBlank()) {
            return new CorrectionResult(question, question, false);
        }

        String original = normalizeText(question);
        String corrected = original;
        for (Map.Entry<String, String> entry : BUSINESS_TERM_FIXES.entrySet()) {
            // 遍历，当corrected在被遍历的 entry.getKey() 中找到匹配项时，就替换掉
            corrected = corrected.replace(entry.getKey(), entry.getValue());
        }
        return new CorrectionResult(original, corrected, !original.equals(corrected));
    }

    // 将中文输入符号换成英文输入符号，并去掉多余的空格
    private String normalizeText(String question) {
        return question.trim()
                .replace('，', ',')
                .replace('？', '?')
                .replace('！', '!')
                .replace('：', ':')
                .replace('；', ';')
                .replaceAll("\\s+", " ");
    }

    public record CorrectionResult(String originalQuestion,// 原始问题
                                   String correctedQuestion, // 纠错问题
                                   boolean changed) // 是否修改
    {}
}
