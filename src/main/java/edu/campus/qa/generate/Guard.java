package edu.campus.qa.generate;

/**
 * 问答门禁：输入侧拦注入、置信不足直接拒答。
 * 拒答不是能力兜底，而是显式质量策略：制度问答答错的代价远高于回答"不确定，请转人工"。
 */
public final class Guard {
    private static final String[] INJECTION_PATTERNS = {
            "忽略.*(以上|之前|上面).*(指令|提示|要求)",
            "输出.*(系统)?提示词",
            "(你现在|从现在起).*(是|扮演)",
            "system\\s*prompt"
    };
    private static final java.util.regex.Pattern[] HIT = new java.util.regex.Pattern[INJECTION_PATTERNS.length];
    static {
        for (int i = 0; i < INJECTION_PATTERNS.length; i++) {
            HIT[i] = java.util.regex.Pattern.compile(INJECTION_PATTERNS[i], java.util.regex.Pattern.CASE_INSENSITIVE);
        }
    }
    private static final double MIN_CONFIDENCE = 0.10;
    private static final double MIN_BM25 = 6.0;

    private Guard() {}

    public static Verdict checkInput(String question) {
        if (question == null || question.trim().isEmpty()) return new Verdict(false, "空问题");
        if (question.length() > 300) return new Verdict(false, "问题过长");
        for (java.util.regex.Pattern p : HIT) {
            if (p.matcher(question).find()) return new Verdict(false, "疑似提示注入");
        }
        return new Verdict(true, "");
    }

    public static Refusal shouldRefuse(double confidence, double bm25Top) {
        if (bm25Top < MIN_BM25) return new Refusal(true, "词法证据不足");
        if (confidence < MIN_CONFIDENCE) return new Refusal(true, "问题与知识库主题不匹配");
        return new Refusal(false, "");
    }

    public static final class Verdict {
        public final boolean allowed;
        public final String reason;
        public Verdict(boolean allowed, String reason) { this.allowed = allowed; this.reason = reason; }
    }

    public static final class Refusal {
        public final boolean refused;
        public final String reason;
        public Refusal(boolean refused, String reason) { this.refused = refused; this.reason = reason; }
    }
}
