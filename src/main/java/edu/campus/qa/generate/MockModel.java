package edu.campus.qa.generate;

import edu.campus.qa.retrieve.Hit;
import edu.campus.qa.text.TextUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 抽取式"生成"：只用证据里的句子，不引入外部知识，便于验证引用是否忠实。
 * 候选句按句内词频稀有度加权；问数量/时间时优先含数字的句子。
 * 真实部署时此处替换为一次大模型调用即可，接口保持一致。
 */
public final class MockModel {
    private static final Pattern QUANTITY_CUE =
            Pattern.compile("多少|几[本册天次个]|多久|多长时间|什么时候|截止|标准|金额");
    private static final Pattern DIGIT = Pattern.compile("\\d");
    private static final Pattern PHONE = Pattern.compile("\\b1[3-9]\\d{9}\\b");
    private static final Pattern ID_CARD = Pattern.compile("\\b\\d{17}[\\dXx]\\b");

    private static final double INPUT_PRICE = 0.0015 / 1000;
    private static final double OUTPUT_PRICE = 0.006 / 1000;

    public static final class Generation {
        public final String text;
        public final List<String> citations;
        public final int promptTokens;
        public final int outputTokens;
        public final double cost;

        Generation(String text, List<String> citations, int promptTokens, int outputTokens) {
            this.text = text;
            this.citations = citations;
            this.promptTokens = promptTokens;
            this.outputTokens = outputTokens;
            this.cost = promptTokens * INPUT_PRICE + outputTokens * OUTPUT_PRICE;
        }
    }

    public Generation generate(String question, List<Hit> hits) {
        if (hits == null || hits.isEmpty()) {
            return new Generation("", new ArrayList<>(), 0, 0);
        }
        Set<String> terms = new HashSet<>(TextUtil.queryTerms(question));
        terms.addAll(TextUtil.expandTerms(question));
        boolean askQuantity = QUANTITY_CUE.matcher(question).find();

        // 同一份制度的候选句，最多取 5 条命中片段
        String topDoc = hits.get(0).getChunk().getDocId();
        List<Hit> sameDoc = new ArrayList<>();
        for (Hit h : hits) {
            if (h.getChunk().getDocId().equals(topDoc)) sameDoc.add(h);
            if (sameDoc.size() >= 5) break;
        }

        List<String> candText = new ArrayList<>();
        List<String> candCite = new ArrayList<>();
        for (Hit h : sameDoc) {
            for (String sent : TextUtil.splitSentences(h.getChunk().getText())) {
                if (sent.length() >= 8) { candText.add(sent); candCite.add(h.citation()); }
            }
        }
        if (candText.isEmpty()) {
            candText.add(hits.get(0).getChunk().getText().substring(0, Math.min(120, hits.get(0).getChunk().getText().length())));
            candCite.add(hits.get(0).citation());
        }

        int n = candText.size();
        Map<String, Integer> df = new HashMap<>();
        List<Set<String>> sentTokens = new ArrayList<>();
        for (String s : candText) {
            Set<String> toks = new HashSet<>(TextUtil.tokenize(s));
            sentTokens.add(toks);
            for (String t : terms) if (toks.contains(t)) df.merge(t, 1, Integer::sum);
        }

        List<double[]> scored = new ArrayList<>(); // [score, index]
        for (int i = 0; i < n; i++) {
            List<Double> isfs = new ArrayList<>();
            for (String t : terms) {
                if (sentTokens.get(i).contains(t)) {
                    isfs.add(Math.log(1 + (double) n / (1 + df.getOrDefault(t, 0))));
                }
            }
            isfs.sort((x, y) -> Double.compare(y, x));
            double score = 0;
            if (!isfs.isEmpty()) {
                score = 1.4 * isfs.get(0) + 0.2 * isfs.subList(1, isfs.size()).stream().mapToDouble(Double::doubleValue).sum();
            }
            if (askQuantity && DIGIT.matcher(candText.get(i)).find()) score += 0.4;
            score -= 0.01 * i;
            scored.add(new double[]{score, i});
        }
        scored.sort((x, y) -> Double.compare(y[0], x[0]));

        Set<String> pickedSet = new LinkedHashSet<>();
        List<String> citations = new ArrayList<>();
        for (double[] item : scored) {
            int idx = (int) item[1];
            String sent = candText.get(idx);
            if (pickedSet.contains(sent)) continue;
            pickedSet.add(sent);
            citations.add(candCite.get(idx));
            if (pickedSet.size() == 2) break;
        }
        if (citations.isEmpty()) citations.add(hits.get(0).citation());

        StringBuilder body = new StringBuilder();
        for (String s : pickedSet) body.append(s);
        String text = body + "\n依据：" + String.join("；", dedup(citations)) + "。";
        text = maskPii(text);

        int promptTokens = question.length();
        for (Hit h : sameDoc) promptTokens += h.getChunk().getText().length();
        return new Generation(text, dedup(citations), promptTokens, text.length());
    }

    private static List<String> dedup(List<String> list) {
        return new ArrayList<>(new LinkedHashSet<>(list));
    }

    /** 手机号与身份证脱敏 */
    public static String maskPii(String text) {
        String t = PHONE.matcher(text).replaceAll(m -> {
            String s = m.group();
            return s.substring(0, 3) + "****" + s.substring(s.length() - 4);
        });
        return ID_CARD.matcher(t).replaceAll(m -> {
            String s = m.group();
            return s.substring(0, 6) + "********" + s.substring(s.length() - 4);
        });
    }
}
