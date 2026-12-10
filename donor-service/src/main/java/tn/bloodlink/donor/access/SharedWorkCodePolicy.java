package tn.bloodlink.donor.access;

import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Default rule (v6): the only constraint on the work code is its shape - exactly 8 characters.
 * No comparison with a code stored per institution (removed on the user's request). Each institution still
 * gets a random 8-character code (e.g. 7KQ2M9XD), shown to the manager in "Mon equipe", but any 8-character
 * string is accepted at sign-up.
 */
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

    /** Only constraint: a string of exactly 8 characters. No per-institution match any more, so no failure is ever recorded. */
    @Override
    public boolean accepts(Place institution, String personName, String personEmail, String presentedCode) {
        return presentedCode != null && presentedCode.strip().length() == LENGTH;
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
        synchronized (q) { prune(q); q.addLast(System.currentTimeMillis()); }
    }

    private static void prune(Deque<Long> q) { long now = System.currentTimeMillis(); while (!q.isEmpty() && now - q.peekFirst() > WINDOW_MS) q.pollFirst(); }
    public static final int LENGTH = 8;
    private static String key(Place p) { return p.getKind() + ":" + p.getCode(); }
}
