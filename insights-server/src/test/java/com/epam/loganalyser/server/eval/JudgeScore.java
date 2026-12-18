package com.epam.loganalyser.server.eval;

/**
 * The judge's rating of one analysis, each from 1 (worst) to 5 (best).
 *
 * @param correctness does the root cause match the reference explanation
 * @param usefulness  would a developer know what to do from the suggested fix
 * @param rationale   one sentence from the judge
 */
public record JudgeScore(int correctness, int usefulness, String rationale) {

    public static final int MIN = 1;
    public static final int MAX = 5;

    public JudgeScore {
        if (correctness < MIN || correctness > MAX || usefulness < MIN || usefulness > MAX) {
            throw new IllegalArgumentException("Scores must be from " + MIN + " to " + MAX + ": correctness "
                    + correctness + ", usefulness " + usefulness);
        }
        rationale = rationale == null ? "" : rationale.strip();
    }
}
