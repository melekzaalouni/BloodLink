package tn.bloodlink.donor.access;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Role check for the NEW routes only. Every other URL (donors, appointments, blood-requests, needs...) passes
 * through unchanged, so existing behaviour does not change.
 * Protected: /api/v1/directory/** (HOSPITAL, BANK; the list of banks and a bank's stock are also open to DONOR), /api/v1/open-requests (DONOR), /api/v1/slots (DONOR), /api/v1/donor-banks (DONOR, v7), /api/v1/access/me and /api/v1/access/password/change (any role),
 * /api/v1/bank-requests (HOSPITAL, BANK), /api/v1/bank-stock (BANK).
 * The verified claims are exposed as request attribute "access.claims".
 */
@Component
public class AccessFilter extends OncePerRequestFilter {
    private static final Map<String, Set<String>> RULES = Map.ofEntries(
            Map.entry("/api/v1/directory/", Set.of("HOSPITAL", "BANK")),
            Map.entry("/api/v1/directory/banks", Set.of("DONOR", "HOSPITAL", "BANK")),
            Map.entry("/api/v1/open-requests", Set.of("DONOR")),
            Map.entry("/api/v1/slots", Set.of("DONOR")),
            Map.entry("/api/v1/donor-banks", Set.of("DONOR")),
            Map.entry("/api/v1/admin/", Set.of("ADMIN")),
            Map.entry("/api/v1/staff", Set.of("HOSPITAL", "BANK")),
            Map.entry("/api/v1/access/me", Set.of("DONOR", "HOSPITAL", "BANK")),
            Map.entry("/api/v1/access/password/change", Set.of("DONOR", "HOSPITAL", "BANK")),
            Map.entry("/api/v1/bank-requests", Set.of("HOSPITAL", "BANK")),
            Map.entry("/api/v1/bank-stock", Set.of("BANK")),
            Map.entry("/api/v1/bank-appointments", Set.of("BANK")));

    private final AccessToken tokens;

    public AccessFilter(AccessToken tokens) {
        this.tokens = tokens;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equals(request.getMethod())) return true; // pré-requête CORS du navigateur : pas de jeton
        String path = request.getRequestURI();
        return RULES.keySet().stream().noneMatch(path::startsWith);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String header = req.getHeader("Authorization");
        Optional<AccessToken.Claims> claims = header != null && header.startsWith("Bearer ")
                ? tokens.verify(header.substring(7)) : Optional.empty();
        if (claims.isEmpty()) {
            res.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Login required");
            return;
        }
        String path = req.getRequestURI();
        Set<String> allowed = RULES.entrySet().stream().filter(e -> path.startsWith(e.getKey()))
                .max(java.util.Comparator.comparingInt(e -> e.getKey().length())).get().getValue(); // règle la plus précise
        if (!allowed.contains(claims.get().role())) {
            res.sendError(HttpServletResponse.SC_FORBIDDEN, "This role cannot use this route");
            return;
        }
        req.setAttribute("access.claims", claims.get());
        chain.doFilter(req, res);
    }
}
