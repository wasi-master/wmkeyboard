package com.wasimaster.wmkeyboard.core.localllm;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/**
 * Runs zenz through the desktop libwmllama exactly as ZenzConverter.kt does:
 * the same prompt, context, sampler, budget and end check. Reads
 * `left context TAB katakana` lines and prints one line for each: the
 * conversion, or `!` and why there is none. Not shipped.
 *
 *   java -cp out com.wasimaster.wmkeyboard.core.localllm.ZenzCheck libwmllama.so model.gguf
 */
public final class ZenzCheck {
    private static final int STOP_END = 0;
    private static final int CONTEXT_TOKENS = 512;
    private static final int THREADS = 2;
    private static final int MAX_READING = 80;

    private static String clean(String text) {
        return text.replace(' ', '　').replace("\n", "");
    }

    private static String convert(long session, String left, String katakana) {
        if (katakana.isEmpty() || katakana.length() > MAX_READING) return "!reading length";
        StringBuilder prompt = new StringBuilder();
        String context = clean(left);
        if (!context.isEmpty()) prompt.append('').append(context);
        prompt.append('').append(clean(katakana)).append('');
        byte[] bytes = prompt.toString().getBytes(StandardCharsets.UTF_8);
        int loaded = LlamaNative.nativePromptRaw(session, bytes, true);
        if (loaded < 0) return "!prompt " + loaded;
        StringBuilder out = new StringBuilder();
        int budget = 2 * katakana.length() + 4;
        for (int i = 0; i < budget; i++) {
            byte[] piece = LlamaNative.nativeNext(session);
            if (piece == null) {
                int reason = LlamaNative.nativeStopReason(session);
                return reason == STOP_END ? out.toString() : "!stop " + reason;
            }
            out.append(new String(piece, StandardCharsets.UTF_8));
        }
        return "!no end: " + out;
    }

    public static void main(String[] args) throws Exception {
        System.load(args[0]);
        long model = LlamaNative.nativeModelOpen(args[1], true, 0);
        if (model == 0) throw new IllegalStateException("llama.cpp would not open " + args[1]);
        long session = LlamaNative.nativeSessionOpen(model, CONTEXT_TOKENS, THREADS, CONTEXT_TOKENS);
        if (session == 0) throw new IllegalStateException("no session");
        LlamaNative.nativeSetSampler(session, 0f, 1, 1f, 0f, 0);
        PrintStream out = new PrintStream(System.out, true, "UTF-8");
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        for (String line; (line = in.readLine()) != null; ) {
            int tab = line.indexOf('\t');
            out.println(convert(session, line.substring(0, tab), line.substring(tab + 1)));
        }
    }

    private ZenzCheck() {}
}
