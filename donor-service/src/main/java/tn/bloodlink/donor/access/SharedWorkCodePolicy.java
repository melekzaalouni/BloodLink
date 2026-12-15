package tn.bloodlink.donor.access;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** One random code per institution, shared by the institution's manager with staff. */
@Component
public class SharedWorkCodePolicy implements WorkCodePolicy {
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; // no 0/O/1/I
    private static final int MAX_FAILS = 5;
    private static final long WINDOW_MS = 60_000;
    private final SecureRandom rnd = new SecureRandom();
    private final Map<String, Deque<Long>> fails = new ConcurrentHashMap<>();

    @Override
    public String newInstitutionCode() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) sb.append(ALPHABET.charAt(rnd.nextInt(ALPHABET.length())));
        return sb.toString();
    }

    @Override
    public boolean accepts(Place institution, String personName, String personEmail, String presentedCode) {
        String expected = institution.getWorkCode();
        if (expected == null || presentedCode == null) return false;
        String candidate = presentedCode.strip();
        return candidate.length() == LENGTH && expected.strip().length() == LENGTH
                && MessageDigest.isEqual(expected.strip().getBytes(StandardCharsets.UTF_8), candidate.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public boolean tooManyFailures(Place p) {
        Deque<Long> q = fails.get(key(p));
        if (q == null) return false;
        synchronized (q) { prune(q); return q.size() >= MAX_FAILS; }
    }

    @Override
    public void recordFailure(Place p) {
        Deque<Long> q = fails.computeIfAbsent(key(p), k -> new ArrayDeque<>());
        synchronized (q) { prune(q); if (q.size() < MAX_FAILS) q.addLast(System.currentTimeMillis()); }
    }

    private static void prune(Deque<Long> q) { long now = System.currentTimeMillis(); while (!q.isEmpty() && now - q.peekFirst() >= WINDOW_MS) q.pollFirst(); }
    public static final int LENGTH = 8;
    private static String key(Place p) { return p.getKind() + ":" + p.getCode(); }
}
