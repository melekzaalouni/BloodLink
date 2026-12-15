package tn.bloodlink.donor.access;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Checks role and active session for protected routes before entering MVC. */
@Component
public class AccessFilter extends OncePerRequestFilter {
    private static final Map<String, Set<String>> RULES = Map.ofEntries(
            Map.entry("/api/v1/directory", Set.of("HOSPITAL", "BANK")),
            Map.entry("/api/v1/directory/banks", Set.of("DONOR", "HOSPITAL", "BANK")),
            Map.entry("/api/v1/donors", Set.of("DONOR", "ADMIN")),
            Map.entry("/api/v1/open-requests", Set.of("DONOR")),
            Map.entry("/api/v1/slots", Set.of("DONOR")),
            Map.entry("/api/v1/donor-banks", Set.of("DONOR")),
            Map.entry("/api/v1/admin", Set.of("ADMIN")),
            Map.entry("/api/v1/staff", Set.of("HOSPITAL", "BANK")),
            Map.entry("/api/v1/access/me", Set.of("DONOR", "HOSPITAL", "BANK")),
            Map.entry("/api/v1/access/password/change", Set.of("DONOR", "HOSPITAL", "BANK")),
            Map.entry("/api/v1/bank-requests", Set.of("HOSPITAL", "BANK")),
            Map.entry("/api/v1/bank-stock", Set.of("BANK")),
            Map.entry("/api/v1/bank-appointments", Set.of("BANK")));

    private final AccessToken tokens;

    private final AccountService accounts;

    public AccessFilter(AccessToken tokens, AccountService accounts) {
        this.tokens = tokens;
        this.accounts = accounts;
    }

    private static String path(HttpServletRequest request) {
        String uri = request.getRequestURI().substring(request.getContextPath().length());
        // Match the same decoded, matrix-parameter-free path segments as Spring MVC.
        StringBuilder path = new StringBuilder();
        for (PathContainer.Element element : PathContainer.parsePath(uri).elements()) {
            path.append(element instanceof PathContainer.PathSegment segment ? segment.valueToMatch() : element.value());
        }
        return path.toString();
    }

    private static boolean under(String path, String root) {
        return path.equals(root) || path.startsWith(root + "/");
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equals(request.getMethod())) return true; // pré-requête CORS du navigateur : pas de jeton
        String path = path(request);
        if ("POST".equals(request.getMethod()) && path.equals("/api/v1/donors")) return true;
        return RULES.keySet().stream().noneMatch(root -> under(path, root));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String header = req.getHeader("Authorization");
        Optional<AccessToken.Claims> claims = header != null && header.startsWith("Bearer ")
                ? tokens.verify(header.substring(7)) : Optional.empty();
        if (claims.isEmpty() || !accounts.isSessionActive(claims.get())) {
            res.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Login required");
            return;
        }
        String path = path(req);
        Set<String> allowed = RULES.entrySet().stream().filter(e -> under(path, e.getKey()))
                .max(java.util.Comparator.comparingInt(e -> e.getKey().length())).get().getValue(); // règle la plus précise
        if (!allowed.contains(claims.get().role())) {
            res.sendError(HttpServletResponse.SC_FORBIDDEN, "This role cannot use this route");
            return;
        }
        req.setAttribute("access.claims", claims.get());
        chain.doFilter(req, res);
    }
}
