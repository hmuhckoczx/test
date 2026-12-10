package edu.campus.qa.text;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 检索层共用的分词与文本归一化。
 * 中文不做词典分词，改用「单字 + 相邻二元组」：校园制度专有名词多
 * （缓考/辅修/绩点），词典容易切错，二元组召回更稳。
 */
public final class TextUtil {
    private TextUtil() {}

    private static final Pattern TOKEN_RE = Pattern.compile("[\\u4e00-\\u9fff]+|[a-zA-Z]+|\\d+");
    private static final Pattern PUNCT_RE = Pattern.compile(
            "[\\s\\u3000，。、；：？！“”‘’（）《》【】…—·,.;:?!()\\[\\]\"'<>/\\\\|~`@#$%^&*+=_-]+");

    private static final Set<String> STOP_TOKENS = new HashSet<>(Arrays.asList(
            "请问", "怎么", "如何", "什么", "哪些", "多少", "是否", "可以", "需要",
            "我们", "我的", "一下", "的话", "吗", "呢", "吧", "啊", "呀", "的", "了",
            "是", "有", "和", "与", "在", "我", "你", "他", "这", "那", "个"));

    private static final Map<String, String[]> SYNONYMS = new LinkedHashMap<>();
    static {
        SYNONYMS.put("时间", new String[]{"时限", "期限", "日期"});
        SYNONYMS.put("多久", new String[]{"期限", "小时", "工作日"});
        SYNONYMS.put("多少钱", new String[]{"费用", "标准", "元"});
        SYNONYMS.put("钱", new String[]{"费用", "元"});
        SYNONYMS.put("几本", new String[]{"册"});
        SYNONYMS.put("几号", new String[]{"日", "发放"});
        SYNONYMS.put("弄坏", new String[]{"损坏", "赔偿"});
        SYNONYMS.put("坏了", new String[]{"损坏", "维修"});
        SYNONYMS.put("报修", new String[]{"维修", "故障"});
        SYNONYMS.put("条件", new String[]{"要求", "资格"});
        SYNONYMS.put("流程", new String[]{"手续", "办理"});
        SYNONYMS.put("限制", new String[]{"不超过", "上限"});
    }

    /** 全角转半角 + 去噪，保证索引与查询用同一套字符 */
    public static String normalize(String text) {
        String n = Normalizer.normalize(text, Normalizer.Form.NFKC);
        return PUNCT_RE.matcher(n).replaceAll(" ").trim();
    }

    /** 中文片段拆为单字 + 二元组；英文/数字整体保留并小写 */
    public static List<String> tokenize(String text) {
        return tokenize(text, true);
    }

    public static List<String> tokenize(String text, boolean dropStop) {
        List<String> tokens = new ArrayList<>();
        Matcher m = TOKEN_RE.matcher(normalize(text));
        while (m.find()) {
            String piece = m.group();
            char first = piece.charAt(0);
            if ((first >= 'a' && first <= 'z') || (first >= 'A' && first <= 'Z') || Character.isDigit(first)) {
                tokens.add(piece.toLowerCase());
                continue;
            }
            for (int i = 0; i < piece.length(); i++) tokens.add(String.valueOf(piece.charAt(i)));
            for (int i = 0; i + 1 < piece.length(); i++) tokens.add(piece.substring(i, i + 2));
        }
        if (dropStop) tokens.removeAll(STOP_TOKENS);
        return tokens;
    }

    /** 按句末标点切分；分号连接的并列款项不切开，避免引用断裂 */
    public static List<String> splitSentences(String text) {
        String[] parts = text.split("(?<=[。！？\\n])");
        List<String> out = new ArrayList<>();
        for (String p : parts) {
            String s = p.trim();
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    /** 用于覆盖率打分的实词集合（去掉单字，避免噪声） */
    public static Set<String> queryTerms(String text) {
        Set<String> set = new HashSet<>();
        for (String t : tokenize(text)) if (t.length() > 1) set.add(t);
        return set;
    }

    /** 查询扩展：只补制度用语，不做通用同义词库，避免召回噪声 */
    public static List<String> expandTerms(String text) {
        List<String> extra = new ArrayList<>();
        for (Map.Entry<String, String[]> e : SYNONYMS.entrySet()) {
            if (text.contains(e.getKey())) extra.addAll(Arrays.asList(e.getValue()));
        }
        return extra;
    }
}
